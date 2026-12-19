#!/bin/sh
# Build and test entry point for ScratchPad.
# Prerequisite: JDK 21. The Gradle wrapper (./gradlew) is added by the first
# task (walking skeleton); it downloads Gradle, Kotlin and Compose itself.
set -eu
cd "$(dirname "$0")/.."
if [ ! -x ./gradlew ]; then
  echo "error: ./gradlew is missing; the walking-skeleton task adds it" >&2
  exit 1
fi
exec ./gradlew --no-daemon test "$@"
