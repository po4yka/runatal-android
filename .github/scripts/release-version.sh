#!/usr/bin/env bash
set -euo pipefail

if [[ $GITHUB_EVENT_NAME == workflow_dispatch ]]; then
    version=$RELEASE_INPUT
else
    [[ $GITHUB_REF_NAME == v* ]] || exit 1
    version=${GITHUB_REF_NAME#v}
fi

# Reserve three digits each for minor and patch. Keep the code below 2100000000.
if [[ ! $version =~ ^(0|[1-9][0-9]{0,3})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})$ ]]; then
    echo 'Expected a numeric release version such as 1.2.3' >&2
    exit 1
fi
code=$((BASH_REMATCH[1] * 1000000 + BASH_REMATCH[2] * 1000 + BASH_REMATCH[3]))
if (( code <= 1 || code >= 2100000000 )); then
    echo 'Release code must exceed the initial build and fit the store limit' >&2
    exit 1
fi

printf 'VERSION_NAME=%s\nVERSION_CODE=%s\nVERSION_TAG=v%s\n' "$version" "$code" "$version" |
    tee -a "$GITHUB_ENV" "$GITHUB_OUTPUT"
