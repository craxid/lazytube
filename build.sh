#!/usr/bin/env bash
# Build Magerin. Butuh JDK 17 dan Gradle 8.9 di PATH.
set -e
cd "$(dirname "$0")"
exec gradle --no-daemon "$@"
