#!/usr/bin/env bash
# Tests scripts/release.sh in a repo made up for it.
set -euo pipefail
run="$(cd "$(dirname "$0")" && pwd)/release.sh"
export GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null
dir=$(mktemp -d); trap 'rm -rf "$dir"' EXIT; cd "$dir"; git init -q

# do_ message file...
do_() { local message=$1; shift; for f in "$@"; do mkdir -p "$(dirname "$f")"; echo "$message" >> "$f"; done; git add -A; git commit -qm "$message"; }
is() { [ "$2" = "$3" ] || { printf 'WRONG %s\n  expected: %s\n  got:      %s\n' "$1" "$2" "$3"; exit 1; }; echo "ok    $1"; }
plan() { "$run" plan "$@" 2>/dev/null | paste -sd' '; }
notes() { "$run" notes "$1" | grep -v '^$' | paste -sd'|'; }
refused() { if "$run" plan "$2" > /dev/null 2>&1; then echo "WRONG $1"; exit 1; fi; echo "ok    $1"; }

do_ start app/a mac/a rules/a; git tag v0.4.0
is "nothing new" "" "$(plan)"
do_ docs README.md; do_ test app/src/test/a; do_ install mac/install.sh; do_ server server/a
is "docs, tests and the server are no reason" "" "$(plan)"

do_ mac1 mac/a
is "a change for the Mac" "tag=mac-v0.4.1 who=mac version=0.4.1 keep=v0.4.0" "$(plan)"
is "its notes" "For the Mac. The phone app is still 0.4.0.|- mac1" "$(notes mac-v0.4.1)"
refused "not for both with a last number" v0.4.1
refused "not with another middle number" mac-v0.5.1
refused "not an old number" mac-v0.4.0
refused "not something else" 0.4.1
git tag mac-v0.4.1
is "released" "" "$(plan)"
is "the same tag, pushed by hand" "tag=mac-v0.4.1 who=mac version=0.4.1 keep=v0.4.0" "$(plan mac-v0.4.1)"
is "its notes, with the tag there" "For the Mac. The phone app is still 0.4.0.|- mac1" "$(notes mac-v0.4.1)"

do_ phone1 app/a
is "a change for the phone, which keeps the newest Mac app" "tag=phone-v0.4.1 who=phone version=0.4.1 keep=mac-v0.4.1" "$(plan)"
git tag phone-v0.4.1
for n in 2 3 4 5 6 7 8 9; do git tag "mac-v0.4.$n"; done
do_ desk shared/src/main/kotlin/dev/kwabena/focus/desk/Desk.kt
is "what a Mac knows is only for the Mac, and 10 comes after 9" "tag=mac-v0.4.10 who=mac version=0.4.10 keep=phone-v0.4.1" "$(plan)"
do_ phone2 app/a
is "one for each is one for both" "tag=v0.5.0 who=both version=0.5.0" "$(plan)"
git tag mac-v0.4.10
is "the phone is left" "tag=phone-v0.4.2 who=phone version=0.4.2 keep=mac-v0.4.10" "$(plan)"

do_ rules1 rules/a
is "the rules are for both" "tag=v0.5.0 who=both version=0.5.0" "$(plan)"
refused "the rules cannot go to one of them" phone-v0.4.2
is "notes leave out what each already has" "- server|- phone2|- rules1" "$(notes v0.5.0)"
is "what the phone has now" phone-v0.4.1 "$("$run" last phone)"
git tag v0.5.0
do_ mac2 mac/a
is "starts again at 1" "tag=mac-v0.5.1 who=mac version=0.5.1 keep=v0.5.0" "$(plan)"
is "a first number by hand" "tag=v1.0.0 who=both version=1.0.0" "$(plan v1.0.0)"

# What the apps are told
says() { "$run" newest "$1" | jq -c "$2"; }
do_ ":bug: (mac): close it again" mac/a; do_ ":white_check_mark: (mac): check that" mac/a; do_ ":sparkles: say \"hello\"" mac/a
is "the newest version, before it has a tag" '"0.5.1"' "$(says mac-v0.5.1 '.mac[0].version')"
is "what is new in it" '[{"fix":true,"text":"Close it again"},{"fix":false,"text":"Say \"hello\""}]' "$(says mac-v0.5.1 '.mac[0].news')"
is "the phone keeps its version" '"0.5.0"' "$(says mac-v0.5.1 '.phone[0].version')"
is "and the ones before" '["0.5.1","0.5.0","0.4.10"]' "$(says mac-v0.5.1 '[.mac[:3][].version]')"
git tag mac-v0.5.1
is "the same with the tag" '"0.5.1"' "$(says mac-v0.5.1 '.mac[0].version')"
