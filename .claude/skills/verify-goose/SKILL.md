---
name: verify-goose
description: Prove that a change to Goose works in the real app, on an Android emulator and on a Mac, both at GitHub. Use it for every bug before it is fixed, for every change to app, mac, shared, rules or server before it is merged, and when somebody asks whether something in Goose works.
---

# Seeing Goose work

Tests show that the rules are right. This shows that an app closes, on a phone and on a Mac, the way it does for the person who uses it. There is no phone or Mac here, so GitHub has them, and `scripts/ci.sh` talks to it.

A bug is seen going wrong first and going right after, with the same steps. Something new is done once from the start to the end, through the screens.

## Which feature

Find what changed in [features/README.md](features/README.md) and read its page before anything else. It says which part to run, how somebody gets there, what has to be true at the end, and what goes wrong while checking it.

## Launch

```sh
branch=fix/picker-scroll
scripts/ci.sh push $branch                                          # HEAD goes there
run=$(scripts/ci.sh start phone $branch parts="sites")              # one part, about six minutes
run=$(scripts/ci.sh start mac $branch parts="sites" os=macos-26)    # one part, about seven, and the wait for a free Mac
scripts/ci.sh wait $run                                             # again as long as it says that it is not done yet
```

For a bug on the Mac start with `os=xcode-27`, which is macOS 27 and what the owner has. Without `os` it is macOS 26.

Without `parts` everything runs: 20 minutes for the phone, 12 for the Mac. Do that once, before merging. While working on it, one part is enough.

GitHub builds the app from the branch and starts it with settings of its own: limits of seconds in place of minutes, and nothing left from before. On the phone `fresh` does that, with what `Remote.kt` knows. On the Mac `mac/check.sh` writes them down before Goose starts. Goose is ready when the phone says `on=true`, and when the Mac's log says `pages ready`. The checks wait for both.

## Doctor

When something looks wrong, first see whether it was worth looking at:

```sh
scripts/ci.sh errors $run        # what was ok and what was not, and why it did not build
```

- `from.txt` with the pictures says which commit they are of. Somebody else's run can have come after yours, and so can your own on another macOS: only the pictures of the last one that finished are kept.
- On the Mac, `ok   starts and serves its page` is the first line. Without it, nothing after it means anything. `log.txt` is what Goose said, with the time of each line, and `check.log` every command with the second it ran at. Both come with the pictures (`scripts/ci.sh pictures`). The artifacts of a run have them too, but a scheduled run cannot download those.
- On the phone, look for `on=true` in the first failure. With `on=false` Android turned the service off, and it is the emulator and not Goose.
- `no button called ..., trusted: false` means that macOS did not let the check press anything.
- Run it once more before believing one failure. Twice the same is real.

## Drive

Each part does what the pages say. For more than that, write steps. They run after the parts, in the same app, and nothing has to be committed for them:

```sh
cat > /tmp/steps.sh <<'S'
window; press "Limits"; press "New group"; names; picture new-group
S
run=$(scripts/ci.sh start mac $branch parts=none steps=@/tmp/steps.sh)
```

`parts=none` runs only the steps. The words are the same on both where that makes sense:

| | phone, in `scripts/phone.sh` and `scripts/hands.sh` | Mac, in `mac/hands.sh` |
| --- | --- | --- |
| start again with other limits | `fresh --ei visit 20 --ei away 30` | the settings in `mac/check.sh`: 8 seconds, then closed for 10 |
| open Goose | `open_ $APP` | `window`, or `press "Goose"` for the menu bar |
| open what is limited | `open_ $ONE`, `open_ $TWO` | `open -b $EDIT` |
| open a website | `go https://example.com` | `go https://example.com` |
| press something | `press "Limits"` | `press "Limits"` |
| what can be pressed | `names` | `names` |
| type | `press "@"; type_ "News"` | `press "Name it"; type_ "News"` |
| wait for something | `until_ blocked 30` | `mark; until_ 8 said "block mac:$EDIT"` |
| what Goose thinks | `state $ONE` | the log, and `$DATA/goose.db` |
| say how it went | `check "it closes" blocked` | `ok "it closes"` or `no "it closes"` |
| picture | `shot closed` | `picture closed` |
| film | `record closing 40; ...; save closing` | `film closing 40; ...; keep` |

Press things by name, never by place. The names are what a screen reader says, so a button without one is a bug too. When a name is not found, the error lists the ones there are.

## Evidence

```sh
scripts/ci.sh pictures try-mac /tmp/seen      # after only some parts. "mac" and "phone" are of the last whole check
```

On the phone, each part that was named is filmed from its start, for three minutes at most: `sort.mp4` for `sort`. The whole check makes pictures only.

Look at every picture and film that has to do with the change. A line that says `ok` is not enough when it is about how something looks.

What counts as proof:

- It was done the way somebody does it: by opening an app or pressing a button. `ask --es do ...` and the pretend phone or Mac in `scripts/mac.mjs` may set the scene, and stand in for the other device. They are not proof that the screen for it works.
- Both what was done and what came of it are there: the app closed, and also what was written down, sent to the server or shown on the other device.
- For a bug: the same steps fail without the change. Say which run that was.

The pictures stay on the `screens` branch until the next run of the same kind, and the logs at GitHub for longer. Link the runs in the pull request.

## Cleanup

GitHub throws the phone and the Mac away, so nothing is left there. Of yours, stop what is not needed any more, and only that: `gh api -X POST repos/ka-fuachie/goose/actions/runs/$run/cancel`. A new run of the Mac on the same branch and the same macOS stops the one before it by itself. Free Macs are few.

Steps that will be needed again belong in a part, as a `check` or an `ok`, and not in a comment. For a bug, commit the new part first and run it before the fix is there: it is on the branch, so `parts` knows it, and its failure is the proof.

## Rules

- Never make a check easier so that it passes. When it is wrong, say why in the commit.
- When a page here is wrong or misses something, correct it in the same pull request as the change. A new feature gets a page, and its part in `scripts/phone.sh` or `mac/check.sh`.
- What cannot be seen at GitHub is listed on each page. Say it in the pull request in place of claiming it.
- The pictures and the logs are public. No address or key of the real server, and nothing from the owner's own phone or Mac.

## Helpers

- `scripts/ci.sh`: `push`, `start`, `wait`, `errors`, `pictures`, `merge`. Without anything after it, it explains itself.
- `scripts/phone.sh`, `scripts/demo.sh`: the parts for the phone, and the ones that are filmed (`parts="demo-join"`).
- `mac/check.sh`: the parts for the Mac. `Goose --shots <folder>` draws every screen of the Mac without using it, in every run.
- `scripts/mac.mjs`: pretends to be the other device. `scripts/local.sh`: a server for the check alone.
- Without GitHub: `./gradlew :rules:jvmTest :shared:jvmTest` for rules, wording and what a Mac knows. See AGENTS.md.
