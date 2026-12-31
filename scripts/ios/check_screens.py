"""Check the rendered artwork in Xcode's exported UI-test screenshots."""
import argparse
from collections import Counter
import json
from pathlib import Path
import subprocess


def check(path, screen):
    # Normalize by width so the checks don't depend on a particular Retina scale.
    width = 200
    raw = subprocess.check_output([
        "ffmpeg", "-v", "error", "-i", str(path), "-frames:v", "1",
        "-vf", f"scale={width}:-1:flags=area", "-pix_fmt", "rgb24", "-f", "rawvideo", "-",
    ])
    height = len(raw) // (width * 3)
    if height < width:
        raise ValueError(f"Expected a portrait screenshot for {screen}: {path.name}")
    pixels = list(zip(raw[::3], raw[1::3], raw[2::3]))

    def textured(x, y, w, h):
        # Quantize to ignore compression noise. Text and selection outlines leave
        # most of an empty region flat, even when their edges add many colors.
        colors = Counter((r // 8, g // 8, b // 8) for row in range(y, y + h)
                         for r, g, b in pixels[row * width + x:row * width + x + w])
        return len(colors) >= 16 and max(colors.values()) < w * h * 0.50

    # Right of the clock/title, between the status bar and playback controls.
    if not textured(112, int(height * 0.14), 74, int(height * 0.13)):
        yield f"{screen}: missing or blank header illustration"
    if screen == "Sleep":
        # Locate both rows by texture, allowing the content above them to wrap.
        # Require flat gutters so the full-width header cannot count as a row.
        rows = [y for y in range(int(height * 0.34), int(height * 0.75), 2)
                if len(set(pixels[y * width + width // 2:(y + 16) * width:width])) <= 3
                and all(textured(x, y, 24, 16) for x in (18, 64, 111, 158))]
        # Require a band of artwork, not a single edge above a caption.
        rows = [y for y in rows if y - 4 in rows and y + 4 in rows]
        if not any(42 <= b - a <= 74 for a in rows for b in rows):
            yield "Sleep: missing or blank illustrations in the two rows of four sounds"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("screenshots", type=Path, help="xcresulttool attachment export directory")
    directory = parser.parse_args().screenshots
    manifest = json.loads((directory / "manifest.json").read_text(encoding="utf-8"))
    missing = {"Alarms", "Sleep"}
    errors = []
    for test in manifest:
        for item in test["attachments"]:
            screen = item["suggestedHumanReadableName"].split("_", 1)[0]
            if screen in ("Alarms", "Sleep"):
                missing.discard(screen)
                errors.extend(check(directory / item["exportedFileName"], screen))
    errors.extend(f"Missing screenshot: {name}" for name in sorted(missing))
    if errors:
        raise SystemExit("\n".join(errors))
    print("Verified alarm and sleep headers and both rows of sleep illustrations.")


if __name__ == "__main__":
    main()
