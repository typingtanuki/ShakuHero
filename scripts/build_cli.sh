#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat <<'USAGE' >&2
Usage: build_cli.sh <tool> [tool ...]

Build one or more standalone desktop CLI JARs. Supported tools:
  transcribe
  play-notation
  render-notation-png
  screen-audio
  acoustic-evidence
  synthetic-phrase
  all
USAGE
}

if [[ $# -eq 0 ]]; then
  usage
  exit 2
fi

if [[ $# -eq 1 && ( "$1" == "-h" || "$1" == "--help" ) ]]; then
  usage
  exit 0
fi

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)"
project_root="$(cd -- "$script_dir/.." && pwd -P)"
tasks=()

for tool in "$@"; do
  case "$tool" in
    transcribe) tasks+=(":composeApp:transcribeCliJar") ;;
    play-notation) tasks+=(":composeApp:playNotationCliJar") ;;
    render-notation-png) tasks+=(":composeApp:renderNotationPngCliJar") ;;
    screen-audio) tasks+=(":composeApp:screenAudioCliJar") ;;
    acoustic-evidence) tasks+=(":composeApp:acousticEvidenceCliJar") ;;
    synthetic-phrase) tasks+=(":composeApp:syntheticPhraseCliJar") ;;
    all) tasks+=(":composeApp:cliJars") ;;
    *)
      printf 'Unknown CLI tool: %s\n' "$tool" >&2
      usage
      exit 2
      ;;
  esac
done

cd "$project_root"
./gradlew "${tasks[@]}" --no-daemon
printf 'CLI JARs are in %s/composeApp/build/libs/.\n' "$project_root"
