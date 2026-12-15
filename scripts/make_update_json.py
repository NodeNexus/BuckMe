#!/usr/bin/env python3
"""Writes update.json for the in-app updater from a signed release APK.

Usage:
    python scripts/make_update_json.py app/build/outputs/apk/release/app-release.apk \
        --url https://example.com/downloads/app-release.apk --notes "What changed"

Then publish BOTH files where the app looks for updates (see the *_UPDATE_URL constant
in the app): update.json at that address, and the APK at --url.

Rules the app enforces, so a release only works when:
  * the APK is signed with the same key as the installed app (use your release key),
  * its versionCode is higher than the installed one (bump it in app/build.gradle.kts),
  * the APK is served over https exactly as hashed here.
"""
import argparse
import glob
import hashlib
import json
import os
import re
import subprocess
import sys


def find_aapt2():
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or os.path.expanduser(
        os.path.join("~", "AppData", "Local", "Android", "Sdk"))
    found = sorted(glob.glob(os.path.join(sdk, "build-tools", "*", "aapt2*")))
    return found[-1] if found else None


def read_versions(apk):
    aapt2 = find_aapt2()
    if not aapt2:
        return None, None
    out = subprocess.run([aapt2, "dump", "badging", apk], capture_output=True, text=True).stdout
    m = re.search(r"versionCode='(\d+)' versionName='([^']*)'", out)
    return (int(m.group(1)), m.group(2)) if m else (None, None)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("apk")
    p.add_argument("--url", required=True, help="https address the APK will be downloaded from")
    p.add_argument("--notes", default="", help="release notes shown in the update dialog")
    p.add_argument("--version-code", type=int, help="only needed if aapt2 is not found")
    p.add_argument("--version-name", help="only needed if aapt2 is not found")
    p.add_argument("--out", default="update.json")
    a = p.parse_args()

    if not a.url.startswith("https://"):
        sys.exit("--url must start with https://")
    if not os.path.isfile(a.apk):
        sys.exit(f"APK not found: {a.apk}")
    if "debug" in os.path.basename(a.apk).lower():
        print("warning: this looks like a debug APK; phones running a release build will refuse it (different signing key).")

    code, name = read_versions(a.apk)
    code = a.version_code or code
    name = a.version_name or name
    if not code or not name:
        sys.exit("Could not read the version from the APK; pass --version-code and --version-name.")

    h = hashlib.sha256()
    with open(a.apk, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)

    manifest = {
        "versionCode": code,
        "versionName": name,
        "apkUrl": a.url,
        "sha256": h.hexdigest(),
        "size": os.path.getsize(a.apk),
        "releaseNotes": a.notes,
    }
    with open(a.out, "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=2)
        f.write("\n")
    print(json.dumps(manifest, indent=2))
    print(f"\nWrote {a.out}. Upload it and the APK, then the apps will offer version {name}.")


if __name__ == "__main__":
    main()
