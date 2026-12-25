#!/usr/bin/env bash
set -euo pipefail

apk=app/build/outputs/apk/release/app-release-unsigned.apk
tools="$ANDROID_HOME/build-tools/37.0.0"
if [[ ! -x "$tools/aapt2" || ! -x "$tools/apksigner" ]]; then
    "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "build-tools;37.0.0"
fi

# Read the package line from the packaged Android manifest, independent of the runner's PATH.
package=$("$tools/aapt2" dump badging "$apk" | sed -n '/^package: /p')
[[ "$package" == *" versionName='$VERSION_NAME'"* ]] || { echo 'APK version name mismatch' >&2; exit 1; }
[[ "$package" == *" versionCode='$VERSION_CODE'"* ]] || { echo 'APK version code mismatch' >&2; exit 1; }
