# Closing something now

Somebody closes a group for a while, because they decided to. That cannot be ended early or made shorter on any device.

## What belongs to it

- Every group but the ones that never close, for 30 minutes, 1 hour, 2 hours or until morning, which is 04:00.
- It starts at once, also for an app that is open, and also during a pass that was used before.
- A pass that is used after it opens it. An app nobody sorted is still asked about, and leaving it out opens it. Nothing else does.
- Closing it again can only make it longer. The latest end counts.
- What Essentials keep open stays open.
- It is history (`shut` in the server's README) and not a setting. What was in the group when it was closed stays closed, also when the group is changed or deleted, so the settings of that moment are kept and sent along (`recent` and `keepShut` in `Rebase.kt`).
- The block screen says until when, and that you closed it yourself. It counts down from 99 minutes on. Beside another reason it shows the one that lasts longest. Focus and the gate can end sooner than it does, so it comes before those.

A group with everything in it that nothing else closes does not ask about its apps, not even when it is closed like this.

## How somebody gets there

Limits, then "Close now" next to the name of the first list that is not closed, or of whatever list there is. With one group that is chosen already.

## Checking it

| | Part | True at the end |
| --- | --- | --- |
| Phone | `close` | it closes an app that is open, it opens by itself, and focus and deleting the group do not open it but a pass does |
| Phone | `share` | closing on one device closes on the other |
| Mac | `close` | the same, together with a pretend phone |

Pictures: `close-app`, `close-now`, `close-limits` and `close-hour` on the phone, `close-phone`, `close-now`, `close-limits` and `close-wall` on the Mac, where the film is `close.mp4`.

There is no button for seconds. `ask --es do shut --ei seconds 16` on the phone and `mac.mjs shut social 10` from the other device do that.

The rules are in `ShutTest`, and the page in `ClosingTest`. `DeskTest` closes groups at random on two devices that are apart. That one needs a server that was just started: `scripts/local.sh start`, then `SHARE_AT=http://127.0.0.1:8787`.

## What goes wrong

- A group that was there this morning cannot be deleted before 04:00 anyway. That deleting one from today opens nothing is only in `ShutTest`, `ClosingTest` and `StoreTest`.
- After a pass the group is closed again for as long as it was closed for.

Only on the owner's devices: a whole evening until 04:00.
