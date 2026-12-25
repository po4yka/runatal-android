#!/usr/bin/env bash
set -euo pipefail
umask 077

# Never load a release secret or publish the verification builds.
store=$(mktemp -d)
trap 'rm -rf "$store"' EXIT
KEY_STORE_PASSWORD=$(openssl rand -hex 16)
export KEY_STORE_PASSWORD KEY_PASSWORD="$KEY_STORE_PASSWORD" KEY_ALIAS=ci
keytool -genkeypair -keystore "$store/test.p12" -storetype PKCS12 \
    -storepass:env KEY_STORE_PASSWORD -keypass:env KEY_PASSWORD \
    -alias "$KEY_ALIAS" -dname 'CN=Runatal CI' -validity 365 -keyalg RSA -keysize 2048
SIGNING_KEY=$(base64 < "$store/test.p12" | tr -d '\n')
export SIGNING_KEY

for field in SIGNING_KEY KEY_ALIAS KEY_STORE_PASSWORD KEY_PASSWORD VERSION_NAME; do
    if env -u "$field" bash .github/scripts/sign-release.sh 2>"$store/error"; then
        echo "Signing accepted a missing $field" >&2
        exit 1
    fi
    grep -Fq "$field: Missing" "$store/error"
done

bash .github/scripts/sign-release.sh
test -s "signed/Runatal-$VERSION_NAME.apk"
test -s "signed/Runatal-$VERSION_NAME.aab"
