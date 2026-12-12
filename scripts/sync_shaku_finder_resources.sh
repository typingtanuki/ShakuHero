#!/usr/bin/env bash
set -euo pipefail

usage() {
  printf 'Usage: %s <shaku-finder-app-ready-resource-directory>\n' "${0##*/}" >&2
}

if [[ $# -ne 1 ]]; then
  usage
  exit 2
fi

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)"
project_root="$(cd -- "$script_dir/.." && pwd -P)"
source_arg="$1"

if [[ ! -d "$source_arg" ]]; then
  printf 'Source directory does not exist: %s\n' "$source_arg" >&2
  exit 1
fi
source_dir="$(cd -- "$source_arg" && pwd -P)"
resource_dir="$project_root/composeApp/src/commonMain/resources/midi/import"

if [[ ! -d "$resource_dir" ]]; then
  printf 'App resource directory does not exist: %s\n' "$resource_dir" >&2
  exit 1
fi
resource_dir="$(cd -- "$resource_dir" && pwd -P)"

case "$source_dir/" in
  "$resource_dir/"*)
    printf 'Source directory cannot be inside the app resource directory.\n' >&2
    exit 1
    ;;
esac
case "$resource_dir/" in
  "$source_dir/"*)
    printf 'Source directory cannot contain the app resource directory.\n' >&2
    exit 1
    ;;
esac

shopt -s nullglob nocaseglob
source_files=("$source_dir"/*.txt)
shopt -u nullglob nocaseglob

valid_files=()
for source_file in "${source_files[@]}"; do
  [[ -f "$source_file" ]] && valid_files+=("$source_file")
done

if ((${#valid_files[@]} == 0)); then
  printf 'No top-level .txt notation resources found in: %s\n' "$source_dir" >&2
  exit 1
fi

for source_file in "${valid_files[@]}"; do
  cp -p "$source_file" "$resource_dir/"
done

printf 'Copied or updated %d notation resource file(s) from %s. Destination-only files were kept.\n' "${#valid_files[@]}" "$source_dir"
