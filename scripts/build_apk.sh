#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)"
project_root="$(cd -- "$script_dir/.." && pwd -P)"

cd "$project_root"
./gradlew :androidApp:assembleDebug --no-daemon
printf 'Debug APK: %s/androidApp/build/outputs/apk/debug/androidApp-debug.apk\n' "$project_root"
