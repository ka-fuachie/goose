#!/usr/bin/env bash
# Runs the checks named in PARTS, and records the app when "demo" is one of them. All of the checks when empty.
set -u
FAILED=0
CHECKS=$(echo " ${PARTS:-} " | sed 's/ demo / /; s/^ *//; s/ *$//')
if [ -n "$CHECKS" ] || [ -z "${PARTS:-}" ]; then scripts/phone.sh $CHECKS || FAILED=1; fi
if [[ " ${PARTS:-} " == *" demo "* ]]; then scripts/demo.sh; fi
exit $FAILED
