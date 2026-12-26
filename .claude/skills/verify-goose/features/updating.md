# Updating

Goose looks for a newer version when it is opened, says what is new, and puts it in.

## What belongs to it

- A card on Today on the phone, and one in the menu bar panel and in Settings on the Mac, with what is new.
- It asks at most once an hour.
- The phone hands the file to Android, which asks the first time. The Mac replaces itself and starts again.
- Only an update that is signed the same is put in.
- History, settings and permissions are still there after it.

## How somebody gets there

By opening Goose when GitHub has a newer release. On the phone: the card, then "Update". On the Mac: "Update" in the panel or in Settings.

## Checking it

GitHub builds two versions, 0.4.8 and 0.4.9, and serves the newer one next to the app.

| | Part | True at the end |
| --- | --- | --- |
| Phone | `update` | the new version goes over the last release, with its tasks and its permission, and one with only the old key is refused |
| Phone | `demo-update` | a film of the card, what Android asks, and Goose open again as 0.4.9 |
| Mac | `update` | `updates itself`, `and is signed the same`, `comes back after it was stopped` |

Pictures: `update-news`, `update-asks` and `update-done` on the phone, `update-getting` and `updated` on the Mac.

A change to how releases are made also needs `scripts/release-test.sh`. It publishes nothing. Neither does any part here.

## What goes wrong

- With `update` in its parts the phone's run takes longer, because it builds the install file too.
- In the other parts the app is 0.4.8 as well, so it finds the real last release at GitHub and shows a card for it. That card is not a bug.
- On the Mac this part puts Goose in Applications and takes it away again at the end. It has to be the last one.
- `it is still allowed to watch` failed once and passed right after, with nothing changed. The line below it says what Android knew about the service. When it fails again, find out why: without that permission nothing closes.
- The phone's part writes a task into the database as root. When a table changes, change that line too.

Only on the owner's devices: his own signing key over what he has installed, and what Samsung asks in place of Android.
