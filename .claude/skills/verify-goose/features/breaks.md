# Breaks after focus

After focus somebody can take a break, and then focus again. They start each of them themselves.

## What belongs to it

- "Take a break" next to stop and pause ends focus, which counts in full, and starts a break. It can be pressed at any time while focus is running.
- What focus closed is open during it, unless something else closes it. The screen says which groups those are.
- It counts down like focus, in mint. It says what is next, which is what focus was about unless that is done, and when it ends.
- At the end it rings once, with "Break is over". It then stays at zero. It starts, closes and opens nothing by itself.
- Starting focus ends it, from wherever that is started. So does stop, which goes back to Today. A break of yesterday is not shown any more.
- It is the same break on the phone and the Mac, and either of them ends it. The phone rings for it. A Mac shows a notice in the corner, and only makes a sound itself when it shares with no phone.
- Its length is set next to that of focus, on the page Mornings. It is 5 minutes until then. Both apply at once, because they close and open nothing.
- It is history (`rest` in the server's README). An app from before it does not know it, and focus that is started there ends it here all the same.
- Usage does not count it as focus, and neither does the morning gate.

## How somebody gets there

Start focus, then the button to the right of Pause on the phone, and between Stop and Pause on the Mac. The lengths are in Limits, then "Focus timer" on the phone and "Mornings" on the Mac.

## Checking it

| | Part | True at the end |
| --- | --- | --- |
| Phone | `break` | `an app that focus closes opens during it`, `it rings when the break is over`, `and nothing starts or closes by itself`, `and closes the app again` |
| Phone | `share` | `a break on the Mac is one here`, and it can be ended here |
| Mac | `break` | the same, together with a pretend phone, in the panel and in the window |

Pictures: `break`, `break-app`, `break-rings`, `break-over` and `share-break` on the phone, `break-panel`, `break-over` and `break-window` on the Mac, where the film is `break.mp4`.

The other device: `mac rest start 40`, `mac rest stop`, and `mac rested`, which says how long the last break was meant to be, and `ended` when somebody ended it. With `phone` in place of `mac` for the check of the Mac.

The rules are in `RestTest`, the words in `FaceTest`, and two devices with the real server in `LinkTest` and `DeskTest`.

## What goes wrong

- Finding a button takes the emulator a few seconds, and the break goes on meanwhile. With less than 20 seconds it is over before anything was looked at.
- A break is only there while there is no focus. The pretend device has to stop focus first.

Only on the owner's devices: how it sounds, and whether it rings on time with the phone asleep for minutes.
