# Going dark when left alone

On the phone, the block screen, the focus timer and a break go dark when nobody touches them, until only the timer is left. During focus and a break the phone also stays on, so that it is a small clock on the desk.

## What belongs to it

- It starts after two seconds and takes three. The ruler, the text and the buttons go, and the timer stays, faint on black. The block screen keeps its headline when it has no timer.
- The first tap brings it all back and presses nothing.
- It comes back by itself when focus reaches its length and when a break is over, together with the ring, and then goes dark again.
- While focus or a break is running and in front, the phone does not turn its screen off. Paused, stopped, over, in any other screen and on the block screen it does, after its own time. The power button always does, and focus goes on.
- The timer moves by a few pixels every minute in the dark, so that it does not burn into the screen.
- As soon as something else is in front, like the home screen, the brightness is what it was. Behind the notifications it is never dark.

## How somebody gets there

Start focus, or open an app that is closed, and wait.

## Checking it

Name the part `dim` when this changes. In the whole check it only does the block screen, because the rest takes five minutes and GitHub stops the whole check after 28. `focus` sees there that the timer goes dark and that the phone stays on.

| | Part | True at the end |
| --- | --- | --- |
| Phone | `dim` | the block screen: `it goes dark when nobody touches it`, `a tap brings it back and presses nothing`, `the block screen does not keep the phone on` |
| Phone | `dim` | focus, with the phone set to turn off after 15 seconds: `and the phone is still on after a minute`, `the ring brings it back too`, and when it is paused `and the phone turns off by itself` |
| Phone | `focus` | `the timer goes dark when nobody touches it`, `and the phone stays on for it, and is dark again after the ring` |
| Phone | `dim` | a break: `and the phone stays on for it`, `the end of it brings it back`, `and then the phone turns off by itself` |

Pictures: `dim` and `dim-back` of the block screen, `dim-focus`, `dim-focus-later` a minute after it, `dim-focus-rings`, `dim-break` and `dim-break-over`. The films are `dim.mp4`, `dim-focus.mp4` and `dim-break.mp4`.

The times, and how it moves, are in `DimTest`.

## What goes wrong

- A picture or a film does not show how bright the screen is. `low` asks Android for that.
- Finding a button takes long enough for the screen to go dark. `press` touches it once more then, and `bright` does that before a picture. With `input tap` the first one only brings it back.
- The emulator has its animations turned off, except in this part. It goes dark at once then, after the two seconds.
- An emulator never turns off while it is charging, which is always. `impatient` changes that and the time, and `patient` puts both back.

Only on the owner's devices: how faint the timer is on a real screen, and what hours of it do to the screen and the battery.
