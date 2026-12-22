#!/usr/bin/env bash
# Runs one conversion slice headless with GitHub Copilot CLI until it is done, blocked or stuck.
#
#   convert-run.sh SLICE TASK_FILE
#
# TASK_FILE holds the issue title and description. Progress is kept in .conversion/SLICE, so another run of
# this script continues where the last one stopped.
# Env: COPILOT_GITHUB_TOKEN; optional COPILOT_MODEL and CONVERT_MAX_PASSES (default 6).
# Exit codes: 0 done or blocked (the caller reads the state), 1 the run could not make progress.
set -uo pipefail

slice="${1:?usage: convert-run.sh SLICE TASK_FILE}"
task_file="${2:?usage: convert-run.sh SLICE TASK_FILE}"
max_passes="${CONVERT_MAX_PASSES:-6}"
dir=".conversion/$slice"
state_script=".github/skills/convert/scripts/conv-state.mjs"

[[ "$slice" =~ ^[a-z0-9][a-z0-9-]*$ ]] || { echo "convert-run: bad slice id '$slice'" >&2; exit 1; }
[ -s "$task_file" ] || { echo "convert-run: task file is missing or empty" >&2; exit 1; }
[ -f "$state_script" ] || { echo "convert-run: $state_script not found: is the conversion kit installed?" >&2; exit 1; }
# An unset repository variable arrives as an empty string, which is not a model name.
[ -n "${COPILOT_MODEL:-}" ] || unset COPILOT_MODEL

state() {
  if [ ! -f "$dir/run.json" ]; then echo missing; return; fi
  local json
  json=$(node "$state_script" next "$dir")   # exits 2 when blocked, still with JSON
  jq -r '.state // "invalid"' <<< "$json" 2>/dev/null || echo invalid
}

fingerprint() {
  [ ! -d "$dir" ] || find "$dir" -type f -exec cksum {} + | LC_ALL=C sort | cksum
}

prompt="Start or continue the conversion slice with the exact id '$slice' (state folder $dir).

The task, taken from a GitHub issue, is:
<task>
$(cat "$task_file")
</task>

This is an unattended run on a GitHub Actions runner.
- Run every stage in order, without stopping, until the slice is done or blocked. Nobody can answer questions.
- If the slice is blocked or a stage failed in an earlier run, look at the recorded reason again and retry that stage.
- PostgreSQL listens on localhost:5432 (user and password: store). Database 'store' is for the original application
  and 'store_java' for the converted one. Both are scratch databases. DATABASE_URL, JDBC_DATABASE_* and TEST_JDBC_*
  are already set.
- The current branch is the slice's branch. Do not switch branches, commit or push: the workflow saves your files.
- Put downloads, tool installations and caches in ${RUNNER_TEMP:-/tmp}, never in the repository or $dir.
- Do not change anything under .github."

for ((pass = 1; pass <= max_passes; pass++)); do
  if [ "$(state)" = "done" ]; then echo "convert-run: slice $slice is done"; exit 0; fi
  before=$(fingerprint)
  echo "::group::Copilot pass $pass of $max_passes"
  copilot --agent=conv-lead --allow-all-tools --no-ask-user -p "$prompt"
  code=$?
  echo "::endgroup::"
  now=$(state)
  echo "convert-run: pass $pass ended, copilot exit code $code, state $now"
  case "$now" in
    done|blocked) exit 0 ;;
    missing) echo "::error::Copilot did not start the slice (exit code $code). Check the token, the model and the log above."; exit 1 ;;
    invalid) echo "::error::$dir/run.json cannot be read"; exit 1 ;;
  esac
  if [ "$before" = "$(fingerprint)" ]; then
    echo "::error::Copilot made no progress in pass $pass (exit code $code)"
    exit 1
  fi
done
echo "::error::Slice $slice is not finished after $max_passes passes. Comment /convert on the issue to continue."
exit 1
