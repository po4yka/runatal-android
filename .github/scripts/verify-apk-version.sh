#!/usr/bin/env bash
set -euo pipefail

apk=app/build/outputs/apk/release/app-release-unsigned.apk
test "$(apkanalyzer manifest version-name "$apk")" = "$VERSION_NAME"
test "$(apkanalyzer manifest version-code "$apk")" = "$VERSION_CODE"
