#!/usr/bin/env bash
# screens.sh <folder> <name>: puts the pictures in a folder on the screens branch, which only ever holds the latest ones.
set -eu
FROM=$1 NAME=$2 WORK=$(mktemp -d)
[ -d "$FROM" ] || exit 0
git fetch -q --depth 1 origin screens 2>/dev/null && git --work-tree="$WORK" checkout -q FETCH_HEAD -- . 2>/dev/null || true
git reset -q
# So that it is clear what they are pictures of.
echo "run ${GITHUB_RUN_ID:-here}, commit $(git log -1 --format='%h %s')" > "$FROM/from.txt"
rm -rf "${WORK:?}/$NAME" && mkdir -p "$WORK/$NAME" && cp "$FROM"/*.* "$WORK/$NAME/"
export GIT_INDEX_FILE="$WORK/.index" GIT_WORK_TREE="$WORK"
git add "$WORK/$NAME" $(cd "$WORK" && ls | sed "s#^#$WORK/#")
TREE=$(git write-tree)
COMMIT=$(git -c user.name=github-actions -c user.email=actions@github.com commit-tree "$TREE" -m ":camera_flash: update $NAME screenshots")
git push -q -f origin "$COMMIT:refs/heads/screens"
