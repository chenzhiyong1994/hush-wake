import XCTest

final class HushWakeUITests: XCTestCase {
    @MainActor
    func testAlarmCreationPersistsAfterRelaunchAndSleepScreenOpens() {
        let app = XCUIApplication()
        app.launch()
        XCTAssertTrue(app.buttons["add-alarm"].waitForExistence(timeout: 10))
        app.buttons["add-alarm"].tap()
        let label = app.textFields["alarm-label"]
        XCTAssertTrue(label.waitForExistence(timeout: 5))
        let monday = app.buttons["repeat-2"]
        XCTAssertTrue(monday.waitForExistence(timeout: 5))
        monday.tap()
        XCTAssertEqual(monday.value as? String, "已选择")
        attachScreenshot("Editor")
        label.tap()
        let original = label.value as? String ?? ""
        label.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: original.count) + "UITest Nap")
        app.buttons["save-alarm"].tap()
        let created = app.buttons["alarm-UITest Nap"].firstMatch
        XCTAssertTrue(created.waitForExistence(timeout: 5))
        app.terminate()
        app.launch()
        XCTAssertTrue(created.waitForExistence(timeout: 10))
        attachScreenshot("Alarms")
        created.tap()
        XCTAssertTrue(label.waitForExistence(timeout: 5))
        XCTAssertEqual(label.value as? String, "UITest Nap")
        XCTAssertEqual(monday.value as? String, "已选择")
        app.buttons["取消"].tap()
        app.tabBars.buttons["助眠"].tap()
        XCTAssertTrue(app.staticTexts["sleep-title"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["sleep-play"].exists)
        let rain = app.buttons["sleep-sound-sleep_rain"]
        for _ in 0..<8 {
            if rain.isHittable { break }
            let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.72))
            let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.52))
            start.press(forDuration: 0.1, thenDragTo: end)
        }
        XCTAssertTrue(rain.isHittable)
        let stream = app.buttons["sleep-sound-gentle_stream"]
        stream.tap()
        XCTAssertEqual(stream.value as? String, "已选择")
        XCTAssertNotEqual(rain.value as? String, "已选择")
        rain.tap()
        XCTAssertEqual(rain.value as? String, "已选择")
        attachScreenshot("Sleep")
        app.tabBars.buttons["说明"].tap()
        XCTAssertTrue(app.navigationBars["关于悄醒"].waitForExistence(timeout: 5))
        attachScreenshot("About")
    }

    @MainActor
    func testOneMinuteAlarmReachesReminderAndCanSnooze() {
        let app = XCUIApplication()
        app.launch()
        let testButton = app.buttons["test-alarm"]
        XCTAssertTrue(app.buttons["add-alarm"].waitForExistence(timeout: 10))
        for _ in 0..<5 {
            if testButton.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(testButton.isHittable)
        testButton.tap()
        XCTAssertFalse(app.buttons["stop-alarm"].exists)
        XCTAssertTrue(app.buttons["stop-alarm"].waitForExistence(timeout: 75))
        let snooze = app.buttons["稍后 5 分钟"]
        XCTAssertTrue(snooze.waitForExistence(timeout: 5))
        // A full-screen cover can be in the accessibility tree before it has settled.
        for _ in 0..<20 {
            if snooze.isHittable && app.frame.contains(snooze.frame) { break }
            Thread.sleep(forTimeInterval: 0.1)
        }
        XCTAssertTrue(snooze.isHittable)
        XCTAssertTrue(app.frame.contains(snooze.frame))
        attachScreenshot("Ringing")
        snooze.tap()
        XCTAssertTrue(app.buttons["add-alarm"].waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons["stop-alarm"].exists)
    }

    @MainActor private func attachScreenshot(_ name: String) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
