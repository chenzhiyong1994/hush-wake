param(
    [string]$Adb = "adb",
    [string]$Apk = "app\build\outputs\apk\debug\app-debug.apk",
    [switch]$KeepData
)

$ErrorActionPreference = "Stop"
$packageName = "com.hushwake.app"
$componentName = "$packageName/.HomeActivity"
$remoteDump = "/sdcard/hushwake-smoke.xml"
$localDump = Join-Path $env:TEMP "hushwake-smoke.xml"
$snapshot = $null

function Invoke-Adb {
    param([Parameter(Mandatory = $true)][string[]]$Arguments)
    $output = & $Adb @Arguments 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "ADB failed: $($Arguments -join ' ')`n$($output -join "`n")"
    }
    return $output
}

function Get-UiXml {
    # Check related labels against the same frame. A tap, scroll or missed match
    # invalidates it so that transitions always get a fresh hierarchy.
    if ($script:snapshot) { return $script:snapshot }
    Invoke-Adb -Arguments @("shell", "uiautomator", "dump", $remoteDump) | Out-Null
    Invoke-Adb -Arguments @("pull", $remoteDump, $localDump) | Out-Null
    $script:snapshot = [xml](Get-Content -LiteralPath $localDump -Raw -Encoding UTF8)
    return $script:snapshot
}

function Move-UiViewport {
    param([xml]$Xml, [switch]$TowardsTop)
    $script:snapshot = $null
    $scroll = $Xml.SelectSingleNode("//node[@package='$packageName' and @class='android.widget.ScrollView' and @scrollable='true']")
    if (!$scroll -or $scroll.bounds -notmatch '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        return
    }
    $x = [int](([int]$matches[1] + [int]$matches[3]) / 2)
    $inset = [int](([int]$matches[4] - [int]$matches[2]) * 0.25)
    $from = [int]$matches[4] - $inset
    $to = [int]$matches[2] + $inset
    if ($TowardsTop) { $from, $to = $to, $from }
    Invoke-Adb -Arguments @("shell", "input", "swipe", $x, $from, $x, $to, "500") | Out-Null
}

function Find-UiNode {
    param([string]$Text, [switch]$TowardsTop)
    for ($attempt = 0; $attempt -lt 4; $attempt++) {
        $xml = Get-UiXml
        $node = $xml.SelectSingleNode("//node[@text='$Text' or @content-desc='$Text']")
        if ($node) {
            return $node
        }
        Move-UiViewport -Xml $xml -TowardsTop:$TowardsTop
        Start-Sleep -Milliseconds 450
    }
    throw "UI text not found after scrolling: $Text"
}

function Tap-UiText {
    param([string]$Text, [switch]$TowardsTop)
    $node = Find-UiNode $Text -TowardsTop:$TowardsTop
    if ($node.bounds -notmatch '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        throw "Invalid bounds for '$Text': $($node.bounds)"
    }
    $left = [int]$matches[1]
    $top = [int]$matches[2]
    $right = [int]$matches[3]
    $bottom = [int]$matches[4]
    $x = [int](($left + $right) / 2)
    $y = [int](($top + $bottom) / 2)
    Invoke-Adb -Arguments @("shell", "input", "tap", $x, $y) | Out-Null
    $script:snapshot = $null
    Start-Sleep -Milliseconds 500
}

function Assert-UiText {
    param([string]$Text)
    Find-UiNode $Text | Out-Null
}

function Assert-UiTextAbsent {
    param([string]$Text)
    $xml = Get-UiXml
    if ($xml.SelectSingleNode("//node[@text='$Text' or @content-desc='$Text']")) {
        throw "Unexpected UI text found: $Text"
    }
}

function Assert-SoundLibrary {
    $sounds = @("绵密夜雨", "林间溪流", "轻柔壁炉", "清晨林鸟", "静夜虫鸣", "旷野微风", "深夜海浪", "远方雷雨")
    $seen = @{}
    for ($attempt = 0; $attempt -lt 4; $attempt++) {
        $xml = Get-UiXml
        foreach ($sound in $sounds) {
            $tile = $xml.SelectSingleNode("//node[@content-desc='$sound' and @clickable='true']")
            if ($tile) { $seen[$sound] = $tile.selected }
        }
        if ($seen.Count -eq $sounds.Count) { break }
        Move-UiViewport -Xml $xml
        Start-Sleep -Milliseconds 450
    }
    $missing = @($sounds | Where-Object { !$seen.ContainsKey($_) })
    if ($missing.Count) { throw "Missing sleep sounds: $($missing -join ', ')" }
    $selected = @($sounds | Where-Object { $seen[$_] -eq "true" })
    if ($selected.Count -ne 1 -or (!$KeepData -and $selected[0] -ne "绵密夜雨")) {
        throw "Expected one selected sleep sound and rain on first launch."
    }
}

Invoke-Adb -Arguments @("install", "-r", $Apk) | Out-Host
if (-not $KeepData) {
    Invoke-Adb -Arguments @("shell", "pm", "clear", $packageName) | Out-Null
}
Invoke-Adb -Arguments @("shell", "pm", "grant", $packageName, "android.permission.BLUETOOTH_CONNECT") | Out-Null
Invoke-Adb -Arguments @("shell", "pm", "grant", $packageName, "android.permission.POST_NOTIFICATIONS") | Out-Null
Invoke-Adb -Arguments @("shell", "cmd", "media_session", "volume", "--stream", "3", "--set", "5") | Out-Null
Invoke-Adb -Arguments @("logcat", "-c") | Out-Null
Invoke-Adb -Arguments @("shell", "am", "force-stop", $packageName) | Out-Null
Invoke-Adb -Arguments @("shell", "am", "start", "-W", "-n", $componentName) | Out-Host
Start-Sleep -Seconds 2

$initial = Get-UiXml
$onboarding = $initial.SelectSingleNode("//node[@text='悄醒' or @text='我已了解播放方式']")
if (!$KeepData -or $onboarding) {
    Tap-UiText "我已了解播放方式"
    Tap-UiText "开始使用"
    Assert-UiText "还没有闹钟"
}

Tap-UiText "闹钟"
Assert-UiText "添加闹钟"
Tap-UiText "助眠声"
Assert-UiText "自启动已确认"
Assert-UiTextAbsent "音量调节"
if (!$KeepData -and !(Get-UiXml).SelectSingleNode("//node[@text='绵密夜雨']")) {
    throw "Rain was not the first player title."
}
Assert-UiText "声音库"
Assert-SoundLibrary
Assert-UiText "定时关闭"
Assert-UiText "结束渐隐"
Tap-UiText "播放助眠声" -TowardsTop
Assert-UiText "暂停助眠声"
Assert-UiText "停止"
$playing = Get-UiXml
$minuteLabels = $playing.SelectNodes("//node[contains(@text,'分钟')]")
if ($minuteLabels.Count -ne 1) {
    throw "Expected one live sleep timer label while playing, found $($minuteLabels.Count)"
}
Tap-UiText "暂停助眠声"
Assert-UiText "继续播放"
Tap-UiText "继续播放"
Assert-UiText "暂停助眠声"
Tap-UiText "停止"
Assert-UiText "播放助眠声"

Tap-UiText "闹钟"
$emptyHome = (Get-UiXml).SelectSingleNode("//node[@text='还没有闹钟']")
if ($emptyHome) {
    Assert-UiTextAbsent "其他闹钟"
    Assert-UiTextAbsent "我的闹钟"
}
Assert-UiText "添加闹钟"
Assert-UiTextAbsent "所有闹钟"
Assert-UiTextAbsent "不同于普通闹钟：悄醒只用媒体音播放，跟随手机媒体音量；连接耳机后只走已验证耳机，断连也不会转到扬声器。"
Assert-UiTextAbsent "确认耳机"
Assert-UiTextAbsent "开始 10 秒隐私测试"
Tap-UiText "添加闹钟" -TowardsTop:(!$emptyHome)
Assert-UiText "新闹钟"
Assert-UiText "唤醒时间"
Tap-UiText "调整时间"
Assert-UiText "设置唤醒时间"
Assert-UiText "15 分钟后"
Tap-UiText "30 分钟后"
Tap-UiText "完成"
Assert-UiText "铃声"
Assert-UiTextAbsent "音量与输出设置"
Assert-UiText "保存闹钟"
Invoke-Adb -Arguments @("shell", "input", "keyevent", "BACK") | Out-Null
Start-Sleep -Milliseconds 500

$appProcessId = (Invoke-Adb -Arguments @("shell", "pidof", $packageName) | Select-Object -First 1).Trim()
$crashLog = (Invoke-Adb -Arguments @("logcat", "-b", "crash", "-d", "-v", "threadtime")) -join "`n"
if (-not $appProcessId -or $crashLog -match "Process: $([regex]::Escape($packageName))") {
    throw "HushWake smoke test found a crash or missing process`n$crashLog"
}

Write-Output "PASS: onboarding, alarm and sleep pages, eight-sound library, sleep controls, alarm time wheels, and editor are alive with PID $appProcessId"
