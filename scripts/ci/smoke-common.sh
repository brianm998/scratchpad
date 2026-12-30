# Shared by the smoke-*.sh scripts. Source it; do not run it.
# These scripts open a window: they only run on GitHub Actions runners.

if [[ "${GITHUB_ACTIONS:-}" != "true" ]]; then
  echo "error: $(basename "$0") opens a window and only runs on GitHub Actions (GITHUB_ACTIONS=true)." >&2
  exit 1
fi

# check_license <folder>
# Finds a file whose path ends in /resources/LICENSE below <folder> and
# compares it with the repository's LICENSE (found from this script's own
# location, not the current folder). Prints an error naming <folder> and
# returns 1 when the file is missing or differs.
check_license() {
  local folder=${1:?usage: check_license <folder>}
  local root found
  root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
  found=$(find "$folder" -path '*/resources/LICENSE' -type f -print -quit)
  if [[ -z "$found" ]]; then
    echo "error: no resources/LICENSE under $folder" >&2
    return 1
  fi
  if ! cmp -s "$root/LICENSE" "$found"; then
    echo "error: $found differs from $root/LICENSE" >&2
    return 1
  fi
  echo "ok: the license under $folder matches the repository license"
}

# smoke_start_and_check <log> <command...>
# Starts the app with SCRATCHPAD_HOME set to a new temporary folder, waits up to
# 60 seconds for scratchpad.db, checks the process is still alive a few seconds
# later, then stops it. Prints the app's output on failure.
smoke_start_and_check() {
  local log=$1
  shift
  local home pid status=0 i
  home=$(mktemp -d)
  export SCRATCHPAD_HOME="$home"
  : > "$log"
  "$@" > "$log" 2>&1 &
  pid=$!

  local found=0
  for ((i = 0; i < 60; i++)); do
    if [[ -f "$home/scratchpad.db" ]]; then found=1; break; fi
    if ! kill -0 "$pid" 2>/dev/null; then break; fi
    sleep 1
  done
  if [[ $found -eq 1 ]]; then
    sleep 5
    if ! kill -0 "$pid" 2>/dev/null; then
      echo "error: the app exited after creating scratchpad.db" >&2
      status=1
    fi
  else
    echo "error: scratchpad.db did not appear in $home within 60 seconds" >&2
    status=1
  fi

  kill "$pid" 2>/dev/null || true
  sleep 2
  kill -9 "$pid" 2>/dev/null || true
  if [[ $status -ne 0 ]]; then
    echo "----- app output -----" >&2
    cat "$log" >&2
    echo "----- end of app output -----" >&2
    return 1
  fi
  echo "ok: the installed app started and created scratchpad.db"
}
