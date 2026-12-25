#!/usr/bin/env bash
set -euo pipefail

# Gradle can return success with unresolved entries in a dependency report.
awk '
    /^debugRuntimeClasspath([[:space:]]|$)/ { found = 1 }
    /[[:space:]]FAILED([[:space:]]|$)/ { print; failed = 1 }
    END { exit (!found || failed) }
' "$1"
