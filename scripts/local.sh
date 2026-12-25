#!/usr/bin/env bash
# local.sh start|again|stop: runs the server on this computer, where the phone on the cable finds it too. "again" keeps what it knew.
# With OLDEST=2 it says that every app there is now is too old.
set -u
cd "$(dirname "$0")/../server"
KEPT=${KEPT:-/tmp/goose-server}
export KEY="a key that is only for tests, and long enough" WRANGLER_SEND_METRICS=false
stop() { [ -f "$KEPT.pid" ] && kill -9 -- "-$(cat "$KEPT.pid")" 2>/dev/null; rm -f "$KEPT.pid"; }
case $1 in
  stop) stop ;;
  start|again)
    stop; [ "$1" = again ] || rm -rf "$KEPT"
    # A Mac has no setsid.
    command -v setsid >/dev/null || setsid() { perl -MPOSIX -e 'POSIX::setsid(); exec @ARGV' "$@"; }
    setsid bash -c "echo \$\$ > '$KEPT.pid'; exec node node_modules/wrangler/bin/wrangler.js dev --ip 127.0.0.1 --port 8787 --inspector-port 0 --persist-to '$KEPT' --var \"KEY:\$KEY\" ${OLDEST:+--var OLDEST:$OLDEST}" > "$KEPT.log" 2>&1 < /dev/null &
    for _ in $(seq 1 60); do curl -s --noproxy '*' -o /dev/null http://127.0.0.1:8787/ && break; sleep 0.5; done
    if command -v adb >/dev/null; then adb reverse tcp:8787 tcp:8787 >/dev/null 2>&1 || true; fi ;;
esac
