#!/usr/bin/env bash
set -euo pipefail

export GITHUB_ENV=/dev/null GITHUB_OUTPUT=/dev/null
for event in push workflow_dispatch; do
    export GITHUB_EVENT_NAME="$event"
    for version in 0.0.2 1.2.3 2099.999.999; do
        case "$version" in
            0.0.2) code=2 ;;
            1.2.3) code=1002003 ;;
            2099.999.999) code=2099999999 ;;
        esac
        output=$(GITHUB_REF_NAME="v$version" RELEASE_INPUT="$version" bash .github/scripts/release-version.sh)
        test "$output" = "$(printf 'VERSION_NAME=%s\nVERSION_CODE=%s\nVERSION_TAG=v%s' "$version" "$code" "$version")"
    done
    for version in '' 0.0.1 01.2.3 1.0 1.2.3-rc 1.1000.0 1.0.1000 2100.0.0 $'1.2.3\nX=Y'; do
        if GITHUB_REF_NAME="v$version" RELEASE_INPUT="$version" bash .github/scripts/release-version.sh 2>/dev/null; then
            echo "Invalid $event version passed validation" >&2
            exit 1
        fi
    done
done
