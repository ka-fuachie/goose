# Closing in the evening

Groups close at a set time and stay closed until 04:00, when the morning gate takes over if it is on.

## What belongs to it

- One time for every night, between 18:00 and 03:45, with its own switch and its own groups. It is off until somebody turns it on.
- The notice comes a minute before, like for any limit.
- The block screen says "done for today" and what comes first tomorrow. It shows no running time and nothing to start.
- A pass opens it. Focus does not, and does not end it either. Essentials stay open.
- Earlier, on, or a group more counts at once. Later, off, or a group fewer waits until 04:00.
- It goes by the time where the device is.
- A device with an app from before it drops it from the settings. The others keep theirs and send it again (`keepNight` in `Rebase.kt`).

## How somebody gets there

Limits, then Mornings on the Mac and "Wind-down" or "Morning gate" on the phone. It is below the rest there, as "Evenings", with the switch "Wind-down".

## Checking it

| | Part | True at the end |
| --- | --- | --- |
| Phone | `night` | the notice, `it closes by itself at that time`, a pass, focus, and turning it off through the screens changes nothing |
| Mac | `night` | the notice, `it closes by itself at that time`, and turning it off changes nothing |

Pictures: `night`, `night-warning`, `night-set` and `night-off` on both, `night-limits` on the phone. The film of the Mac is `night.mp4`.

Both parts have it start soon, whatever the time is: after 80 seconds on the phone, so the notice comes a minute before, and after 20 on the Mac, where the whole check has little time left. In steps on the phone: `fresh --ei visit 3000 --ei night 80`.

## What goes wrong

- A run around 04:00 can end the evening in the middle of the part. Run it again.
- Midnight, 04:00, the gate after it and another time zone are only in `NightTest`, because Goose does not follow a clock that is changed by hand.
- With less than a minute until it starts the notice comes at once. That is right.

Only on the owner's devices: a whole night, with both.
