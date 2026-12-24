#!/usr/bin/env bash
# Runs the checks named in PARTS, all of them when it is empty. "demo" records the app too, and "demo-gate" only that part.
set -u
FAILED=0
CHECKS= DEMOS=
for part in ${PARTS:-}; do
  case $part in demo) DEMOS="rest gate share" ;; demo-*) DEMOS="$DEMOS ${part#demo-}" ;; *) CHECKS="$CHECKS $part" ;; esac
done
if [ -n "$CHECKS" ] || [ -z "$DEMOS" ]; then scripts/phone.sh $CHECKS || FAILED=1; fi
if [ -n "$DEMOS" ]; then scripts/demo.sh $DEMOS; fi
exit $FAILED
