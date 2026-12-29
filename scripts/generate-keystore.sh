#!/usr/bin/env bash
set -euo pipefail

KEYSTORE="release-keystore.jks"
KEY_ALIAS="opinionated"
VALID_DAYS=18250

keytool -genkeypair \
  -alias "$KEY_ALIAS" \
  -keyalg RSA \
  -keysize 2048 \
  -dname "cn=AntennaPod Opinionated, ou=Development, o=Fork, c=US" \
  -validity "$VALID_DAYS" \
  -keystore "$KEYSTORE" \
  -storepass android \
  -keypass android \
  -storetype JKS

keytool -list -v -keystore "$KEYSTORE" -alias "$KEY_ALIAS" -storepass android -keypass android
