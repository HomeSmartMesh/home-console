"""Offers the built release APK to the installed app, through the gateway on Silent.

Usage: publish_release.py [build output folder] [published folder]
"""

import hashlib
import json
import os
import shutil
import sys
from pathlib import Path

KEEP = 3


def publish(build: Path, target: Path) -> dict:
    element = json.loads((build / "output-metadata.json").read_text())["elements"][0]
    code = element["versionCode"]
    apk = build / element["outputFile"]
    release = {
        "versionCode": code, "versionName": element["versionName"], "file": f"HomeApp-{code}.apk",
        "size": apk.stat().st_size, "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
    }
    target.mkdir(parents=True, exist_ok=True)
    current = target / "version.json"
    if current.exists():
        known = json.loads(current.read_text())
        if known["versionCode"] > code:
            raise SystemExit(f"Version {known['versionCode']} is already published, {code} is older")
        if known["versionCode"] == code and known["sha256"] != release["sha256"]:
            raise SystemExit(f"Version {code} is already published with other content. Raise versionCode")
    # The app reads version.json first, so it changes last and in one step.
    copy = target / (release["file"] + ".new")
    shutil.copyfile(apk, copy)
    os.replace(copy, target / release["file"])
    new = target / "version.json.new"
    new.write_text(json.dumps(release, indent=2) + "\n")
    os.replace(new, current)
    apks = sorted(target.glob("HomeApp-*.apk"), key=lambda path: int(path.stem.split("-")[1]))
    for old in apks[:-KEEP]:
        old.unlink()
    return release


if __name__ == "__main__":
    home = Path.home()
    build = Path(sys.argv[1]) if len(sys.argv) > 1 else home / "android/home-console/android/app/build/outputs/apk/release"
    target = Path(sys.argv[2]) if len(sys.argv) > 2 else home / ".local/share/home-app"
    print("Published for the app:", json.dumps(publish(build, target)))
