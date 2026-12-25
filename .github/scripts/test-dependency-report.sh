#!/usr/bin/env bash
set -euo pipefail

check_report() {
    bash .github/scripts/check-dependencies.sh /dev/stdin
}

tree=$'debugRuntimeClasspath - Runtime classpath\n+--- example:module:1.0'
check_report <<< "$tree"
for report in '' "$tree FAILED" "$tree FAILED (*)" 'releaseRuntimeClasspath'; do
    if check_report <<< "$report" > /dev/null; then
        echo 'Incomplete dependency report accepted' >&2
        exit 1
    fi
done
