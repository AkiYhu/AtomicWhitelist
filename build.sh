#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

WORKSPACE="${ATOMICWHITELIST_WORKSPACE:-$ROOT/../AtomicWhitelist-Workspace}"
SECRETS="${ANDROID_SECRETS:-$ROOT/../AndroidSecrets}"
if [ -d "$WORKSPACE" ]; then
  export ATOMICWHITELIST_WORKSPACE="$WORKSPACE"
fi
if [ -d "$ROOT/../android-build/sdk" ] && [ -z "${ANDROID_HOME:-}" ]; then
  export ANDROID_HOME="$ROOT/../android-build/sdk"
fi

GRADLE_ARGS=()
if [ -d "$WORKSPACE" ]; then
  GRADLE_ARGS+=(
    --project-cache-dir "$WORKSPACE/.gradle-project"
    "-Pkotlin.project.persistent.dir=$WORKSPACE/.kotlin"
  )
fi

# Signing config/keys live outside the source tree (AndroidSecrets). Pass them
# as Gradle properties so a previously started Gradle daemon cannot keep stale
# environment variables.
if [ -z "${SIGNING_STORE_FILE:-}" ] && [ -f "$SECRETS/signing.properties" ]; then
  # shellcheck disable=SC1090
  set -a
  . "$SECRETS/signing.properties"
  set +a
  SIGNING_STORE_FILE="${SIGNING_STORE_FILE:-${storeFile:-}}"
  SIGNING_STORE_PASSWORD="${SIGNING_STORE_PASSWORD:-${storePassword:-}}"
  SIGNING_KEY_ALIAS="${SIGNING_KEY_ALIAS:-${keyAlias:-}}"
  SIGNING_KEY_PASSWORD="${SIGNING_KEY_PASSWORD:-${keyPassword:-${storePassword:-}}}"
fi
if [ -n "${SIGNING_STORE_FILE:-}" ] && [ -f "$SIGNING_STORE_FILE" ] \
  && [ -n "${SIGNING_STORE_PASSWORD:-}" ] && [ -n "${SIGNING_KEY_ALIAS:-}" ] \
  && [ -n "${SIGNING_KEY_PASSWORD:-}" ]; then
  GRADLE_ARGS+=(
    "-Psigning.storeFile=$SIGNING_STORE_FILE"
    "-Psigning.storePassword=$SIGNING_STORE_PASSWORD"
    "-Psigning.keyAlias=$SIGNING_KEY_ALIAS"
    "-Psigning.keyPassword=$SIGNING_KEY_PASSWORD"
  )
fi

exec ./gradlew "${GRADLE_ARGS[@]}" :app:assembleRelease "$@"
