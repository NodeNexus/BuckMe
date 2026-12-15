# In-app updates (BuckMe)

The app checks for a new version when it opens (at most every 12 hours) and from
Settings → Check for updates. It reads one small file:

    https://github.com/NodeNexus/BuckMe/releases/latest/download/update.json

## Publishing a new version

1. In `app/build.gradle.kts` raise `versionCode` (must be higher than the installed one) and set `versionName`.
2. Build a release APK signed with the **same key as the version people have installed**:
   `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.
3. Make update.json (reads the version from the APK and computes its SHA-256):

       python scripts/make_update_json.py app/build/outputs/apk/release/app-release.apk --url <https address of the APK> --notes "What changed"

4. Create a GitHub release in NodeNexus/BuckMe and attach both `app-release.apk` and `update.json` (use `--url https://github.com/NodeNexus/BuckMe/releases/download/<tag>/app-release.apk`). The repository must exist and be **public**. The URL is `BUCKME_UPDATE_URL` in `BuckMeUpdates.kt`.

## What the app checks before installing

* update.json and the APK come over https.
* The APK matches the published SHA-256 (and size).
* The APK is this app (same package name), is exactly the published versionCode, is newer than
  the installed version, and is signed with the same certificate as the installed app.
* Android's installer then asks the user to confirm. On first use the user must allow
  "Install unknown apps" for BuckMe; the dialog explains this.

If any check fails, nothing is installed and the dialog says why. A version the user
postpones with "Later" is not offered again automatically for a day (a manual check still shows it).
