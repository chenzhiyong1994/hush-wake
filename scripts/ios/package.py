"""Package the unsigned device app and simulator app from verified Xcode builds."""
from pathlib import Path
import argparse
import hashlib
import plistlib
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[2]


def archive(source: Path, destination: Path, prefix: str):
    with zipfile.ZipFile(destination, "w", zipfile.ZIP_DEFLATED) as bundle:
        for file in sorted(source.rglob("*")):
            if file.is_file():
                bundle.write(file, str(Path(prefix) / file.relative_to(source)))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--device", type=Path, required=True)
    parser.add_argument("--simulator", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    device = args.device.resolve()
    with (device / "Info.plist").open("rb") as file:
        info = plistlib.load(file)
    assert info["CFBundleIdentifier"] == "com.hushwake.app.ios"
    assert info["CFBundleSupportedPlatforms"] == ["iPhoneOS"], "A simulator app cannot be shipped as the device IPA"
    project = (ROOT / "ios/project.yml").read_text(encoding="utf-8")
    expected_version = re.search(r'MARKETING_VERSION:\s*"([^"]+)"', project).group(1)
    expected_build = re.search(r'CURRENT_PROJECT_VERSION:\s*"([^"]+)"', project).group(1)
    assert info["CFBundleShortVersionString"] == expected_version, "Xcode bundle version differs from the project version"
    assert info["CFBundleVersion"] == expected_build, "Xcode build number differs from the project build"
    assert "audio" in info.get("UIBackgroundModes", []), "Background sleep playback requires the audio mode"
    assert info.get("CFBundleDisplayName") == "悄醒", "Application display identity was overwritten"
    assert (device / info["CFBundleExecutable"]).is_file()
    assert not (device / "embedded.mobileprovision").exists(), "Public unsigned build must contain no provisioning profile"
    assert not (device / "_CodeSignature").exists(), "Unexpected signing state"
    for bundle in (device, args.simulator):
        assert len(list(bundle.glob("*.m4a"))) == 14, f"Incomplete offline audio in {bundle.name}"
        assert len(list(bundle.glob("wake_*.jpg"))) == 9, f"Incomplete illustrations in {bundle.name}"
    architectures = subprocess.check_output(["xcrun", "lipo", "-archs", str(device / info["CFBundleExecutable"])], text=True)
    assert "arm64" in architectures.split(), "The device app must include arm64"
    with (args.simulator / "Info.plist").open("rb") as file:
        simulator = plistlib.load(file)
    assert simulator["CFBundleSupportedPlatforms"] == ["iPhoneSimulator"]
    for key in ("CFBundleIdentifier", "CFBundleShortVersionString", "CFBundleVersion"):
        assert simulator[key] == info[key], f"Simulator and device bundles disagree on {key}"
    version = info["CFBundleShortVersionString"]
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=True)
    archive(device, output / f"HushWake-iOS-{version}-beta-unsigned.ipa", "Payload/HushWake.app")
    archive(args.simulator.resolve(), output / f"HushWake-iOS-{version}-beta-simulator.zip", "HushWake.app")
    shutil.copy(ROOT / "docs/ios-install.md", output / "INSTALL.md")
    shutil.copy(ROOT / "docs/audio-credits.md", output / "AUDIO-CREDITS.md")
    shutil.copy(ROOT / "LICENSE", output / "LICENSE")
    commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    (output / "BUILD.txt").write_text(
        f"Source commit: {commit}\niOS {version} beta\nBuild: {expected_build}\nSigning: UNSIGNED (device)\n",
        encoding="utf-8",
    )
    files = sorted(path for path in output.iterdir() if path.is_file() and path.name != "SHA256SUMS.txt")
    checksums = "".join(f"{hashlib.sha256(path.read_bytes()).hexdigest()}  {path.name}\n" for path in files)
    (output / "SHA256SUMS.txt").write_text(checksums, encoding="utf-8")
    print(f"Packaged {version} from {commit}; device IPA requires user signing before installation.")


if __name__ == "__main__":
    main()
