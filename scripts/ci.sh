#!/usr/bin/env bash
# Has GitHub build and check a commit, for a computer that has no Android or Mac to do it with. Needs gh and jq.
#   scripts/ci.sh push <branch>                    puts HEAD on a branch like fix/picker-scroll, over what was there
#   scripts/ci.sh start <workflow> <branch> [input=value...]    starts build, mac, phone or server, and says the number of the run
#   scripts/ci.sh wait <run> [seconds]             waits until it is done, 540 by default. 0 passed, 1 failed, 2 not done yet
#   scripts/ci.sh errors <run>                     what went wrong, and what the checks said
#   scripts/ci.sh pictures <build|mac|phone> <folder>    the latest pictures and recordings
set -uo pipefail
REPO=${REPO:-repos/ka-fuachie/goose}
api() { timeout 40 gh api "$@"; }

push() {
  case $1 in
    main) echo "Push main yourself, when everything has passed"; exit 1 ;;
    fix/?*|feature/?*|docs/?*) ;;
    *) echo "Name it after what is done there, like fix/picker-scroll, feature/scratchpad or docs/server-setup"; exit 1 ;;
  esac
  git push -q -f origin "HEAD:refs/heads/$1"
}

start() {
  local workflow=$1 branch=$2 inputs=() before run; shift 2
  for one in "$@"; do inputs+=(-f "inputs[${one%%=*}]=${one#*=}"); done
  local newest="$REPO/actions/workflows/$workflow.yml/runs?per_page=1&event=workflow_dispatch"
  before=$(api "$newest" --jq '.workflow_runs[0].id // 0')
  api -X POST "$REPO/actions/workflows/$workflow.yml/dispatches" -f ref="$branch" ${inputs[@]+"${inputs[@]}"} || exit 1
  for _ in $(seq 30); do
    sleep 2
    run=$(api "$newest" --jq '.workflow_runs[0].id // 0')
    [ "$run" = "$before" ] || { echo "$run"; return; }
  done
  echo "It did not start" >&2; exit 1
}

# GitHub gives up on a job that found no free Mac in fifteen minutes. Nothing ran then, so it is asked again.
unlucky() { [ "$(api "$REPO/actions/runs/$1/jobs" --jq '[.jobs[] | select(.conclusion == "cancelled" and (.steps | length) == 0)] | length')" -gt 0 ]; }

wait_() {
  local run=$1 until=$((SECONDS + ${2:-540})) status
  while [ $SECONDS -lt $until ]; do
    status=$(api "$REPO/actions/runs/$run" --jq '.status + " " + (.conclusion // "")') || status=
    case $status in
      "completed success") echo passed; return 0 ;;
      completed*)
        if unlucky "$run"; then
          echo "no Mac was free, asking again"
          api -X POST "$REPO/actions/runs/$run/rerun-failed-jobs" >/dev/null 2>&1 || api -X POST "$REPO/actions/runs/$run/rerun" >/dev/null
          sleep 15
        else echo failed; return 1; fi ;;
    esac
    sleep 5
  done
  echo "not done yet"; return 2
}

errors() {
  for job in $(api "$REPO/actions/runs/$1/jobs" --jq '.jobs[] | select(.conclusion != "skipped") | .id'); do
    api "$REPO/actions/jobs/$job" --jq '"\(.name): \(.conclusion)"'
    api "$REPO/actions/jobs/$job/logs" 2>/dev/null | sed 's/^[0-9TZ:.-]* //' |
      grep -E "^e: |[0-9]+: error:|^FAIL|^ok |^ +(ok|FAIL) |Task .*FAILED|> .* FAILED$|AssertionError|What went wrong|FATAL EXC|##\[error|^[0-9]+ failed|^all good|tests? completed|Fatal" | sort -u | cut -c1-300 | head -90
  done
}

pictures() {
  mkdir -p "$2"
  git fetch -q --depth 1 origin screens && git archive FETCH_HEAD "$1" | tar -x -C "$2" && ls "$2/$1"
}

case ${1:-} in
  push|start|errors|pictures) "$@" ;;
  wait) shift; wait_ "$@" ;;
  *) sed -n '2,8s/^# \{0,1\}//p' "$0"; exit 1 ;;
esac
