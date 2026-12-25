#!/usr/bin/env bash
# What to release next, and what to say about it.
#   scripts/release.sh plan [tag]   what the next release is, from the folders that changed. Says nothing if nothing did
#   scripts/release.sh last device  the release that a phone or mac has now
#   scripts/release.sh notes tag    the commits that are new in it, without those about tests, building and docs
#   scripts/release.sh newest tag   the same for the apps, as goose.json: what is new in every version, so they can tell
#
# v0.5.0 is for the phone and the Mac. phone-v0.5.1 and mac-v0.5.1 are for one of them.
set -euo pipefail

stop() { echo "::error::$1" >&2; exit 1; }
number() { echo "${1##*v}"; }
middle() { number "$1" | cut -d. -f1,2; }

# The newest release that a device got: its own, or one for both.
last() { git tag --merged HEAD | { grep -E "^($1-)?v[0-9]+\.[0-9]+\.[0-9]+$" || true; } | { grep -vxF -- "${TAG:-}" || true; } | sed 's/.*v//' | sort -V | tail -1 | {
  read -r n || exit 0
  if git rev-parse -q --verify "refs/tags/$1-v$n" > /dev/null; then echo "$1-v$n"; else echo "v$n"; fi; }; }

# Reads files, and says which devices get something new from them.
for_whom() {
  while read -r file; do
    case $file in
      */src/test/*|*.md|mac/check.sh|mac/crash.sh|mac/install.sh|mac/sign.sh|mac/cert.txt) ;;
      app/*|shared/src/jvm/*) echo phone ;;
      mac/*|shared/src/*/desk/*) echo mac ;;
      server/*) echo server ;;
      rules/*|shared/*|gradle/*|gradle.properties|*.gradle.kts) echo both ;;
    esac
  done | sort -u
}
changed() { git diff --name-only "${1:-$(git hash-object -t tree /dev/null)}" HEAD | for_whom; }

plan() {
  TAG=${1:-}
  local both phone mac
  both=$(last both) phone=$(last phone) mac=$(last mac)
  if [ -z "$TAG" ]; then
    local new=""
    if changed "$both" | grep -qx both; then new=both; else
      if changed "$phone" | grep -qx phone; then new=phone; fi
      if changed "$mac" | grep -qx mac; then new=${new:+both}; new=${new:-mac}; fi
    fi
    case $new in
      "") echo "Nothing new since the last release" >&2; return ;;
      both) TAG=v$(middle "$both" | awk -F. '{ print $1 "." $2 + 1 }').0 ;;
      *) TAG=$new-v$(number "${!new}" | awk -F. '{ print $1 "." $2 "." $3 + 1 }') ;;
    esac
  fi
  [[ $TAG =~ ^((phone|mac)-)?v[0-9]+\.[0-9]+\.[0-9]+$ ]] || stop "$TAG should look like v0.5.0, phone-v0.5.1 or mac-v0.5.1"
  local who=${BASH_REMATCH[2]:-both} before
  if [ "$who" = both ]; then
    [[ $TAG == *.0 ]] || stop "The last number of $TAG should be 0, because it is for both"
    before=$(printf '%s\n' "$phone" "$mac")
  else
    [ "$(middle "$TAG")" = "$(middle "$both")" ] || stop "$TAG should start with $(middle "$both"), like the last release for both"
    if changed "$both" | grep -qx both; then stop "The rules or what is shared changed since $both, so this has to be for both"; fi
    before=${!who}
  fi
  for old in $before; do
    [ "$(printf '%s\n' "$(number "$old")" "$(number "$TAG")" | sort -V | tail -1)" != "$(number "$old")" ] || stop "$TAG should be newer than $old"
  done
  echo "tag=$TAG"
  echo "who=$who"
  echo "version=$(number "$TAG")"
  # The release also has the other app, as it was, so that the newest release always has both.
  case $who in phone) echo "keep=$mac" ;; mac) echo "keep=$phone" ;; esac
}

notes() {
  TAG=$1
  local who phone mac both
  both=$(last both) phone=$(last phone) mac=$(last mac)
  [ -n "$both" ] || { echo "First version."; return; }
  case $TAG in
    phone-*) who=phone; echo "For the phone. The Mac app is still $(number "$mac")."; echo ;;
    mac-*) who=mac; echo "For the Mac. The phone app is still $(number "$phone")."; echo ;;
    *) who="phone mac" ;;
  esac
  git log --reverse --format=%H "$both..HEAD" | while read -r commit; do
    local gets new=""
    gets=$(git show --format= --name-only "$commit" | for_whom)
    case $gets in *both*) gets="phone mac" ;; esac
    for device in $who; do
      if grep -qw "$device" <<< "$gets" && ! git merge-base --is-ancestor "$commit" "${!device}"; then new=yes; fi
    done
    # The server is already updated, but this is where people see what happened to it.
    if [ "$gets" = server ] && [ "$who" = "phone mac" ]; then new=yes; fi
    if [ -n "$new" ]; then git show -s --format='- %s' "$commit"; fi
  done
}

# Commits with these are something people notice. The rest is left out of what the apps say.
NOTICED='sparkles|bug|ambulance|lipstick|children_crossing|zap|lock|speech_balloon|wheelchair'

# The versions one device got, the newest first. With $TAG on top when it is one of them, which may not be a tag yet.
versions() {
  case $TAG in v*|"$1"-*) echo "$TAG" ;; esac
  git tag --merged HEAD | { grep -E "^($1-)?v[0-9]+\.[0-9]+\.[0-9]+$" || true; } | { grep -vxF -- "$TAG" || true; } | sed 's/\(.*v\)\(.*\)/\2 \1\2/' | sort -rV | cut -d' ' -f2
}

newest() {
  TAG=$1
  for device in phone mac; do
    local later="" at=HEAD
    for tag in $(versions "$device" | head -${MOST:-12}) ""; do
      # What is in a version is known once the one before it is.
      if [ -n "$later" ] && [ -n "$tag" ]; then
        git log --reverse --format=%H "$tag..$at" | while read -r commit; do
          git show --format= --name-only "$commit" | for_whom | grep -qxE "$device|both" || continue
          git show -s --format=%s "$commit" | sed -nE "s/^:($NOTICED): *(\([a-z]+\): *)?(.*)$/\1\t\3/p"
        done | jq -R -s --arg device "$device" --arg version "$(number "$later")" '{$device, $version, news: [split("\n")[] | select(. != "") | split("\t") | {fix: (.[0] == "bug" or .[0] == "ambulance"), text: ((.[1][:1] | ascii_upcase) + .[1][1:])}]}'
      fi
      [ -n "$tag" ] || break
      later=$tag
      if git rev-parse -q --verify "refs/tags/$tag" > /dev/null; then at=$tag; else at=HEAD; fi
    done
  done | jq -s 'group_by(.device) | map({key: .[0].device, value: map({version, news})}) | from_entries'
}

case ${1:-} in
  last) last "$2" ;;
  newest) newest "$2" ;;
  plan) plan "${2:-}" ;;
  notes) notes "$2" ;;
  *) sed -n '2,8s/^# \{0,1\}//p' "$0"; exit 1 ;;
esac
