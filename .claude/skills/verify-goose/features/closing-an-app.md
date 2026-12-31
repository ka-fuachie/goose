# Closing an app

An app in a group closes when the time of that group is used up, and opens again by itself.

## What belongs to it

- Time counts while the app can be seen, for all apps of the group together.
- A minute before the end there is a notice. On the Mac it counts down.
- At the end the block screen comes. Opening the app again brings it back, and does not make the break longer.
- Away for as long as the break takes: all of the time is there again.
- The break is the same after a crash, a restart and a changed clock.
- A window over others and split screen count too.
- Focus, the morning gate and passes close and open the same way.
- On the phone, the block screen goes dark when nobody touches it for two seconds, until only the timer is left, or the headline when there is none. The first tap brings it back and presses nothing.

## How somebody gets there

By opening an app that is in a group. Nothing in Goose has to be open.

## Checking it

| | Part | True at the end |
| --- | --- | --- |
| Phone | `visits` | `the visit closes both`, after 73 to 77 seconds, and `it opens again after the break` |
| Phone | `dim` | `it goes dark when nobody touches it`, `a tap brings it back and presses nothing`, and `the home screen is not dark` |
| Phone | `focus` | the gate closes it, a pass opens it, focus closes it |
| Phone | `window split restart` | closes there too, and the break is the same after a restart |
| Mac | `limits` | `closes an app` and `the app is out of sight`, and `closed.txt` says how long before it the notice came |
| Mac | `slow` | `sees an app beside a browser that does not answer`, `and closes it in time`, with Edge stopped while its window still shows |
| Mac | `clock` | `a clock that is changed by hand opens nothing`, and Goose runs no command in the middle of drawing |

Pictures: `warning`, `limit` and `dim` on the phone, `warning` and `wall` on the Mac. The film of the Mac is `limits.mp4`.

A faster try on the phone:

```sh
fresh --ei visit 20 --ei away 30
record closing 40; open_ $ONE; until_ blocked 30; sleep 2; save closing
check "it closes" blocked
```

With less than a minute allowed the notice comes at once. That is right.

## What goes wrong

- A picture or a film of the phone does not show how bright the screen is. `low` in the part `dim` asks Android for that.
- `$ONE` is Contacts and `$TWO` Calendar, because the phone, the clock and Settings are never closed.
- Looking at the screen with `press` or `names` stops the accessibility service for a moment. Do not do it while time has to be counted.
- On the Mac a hidden app is a closed one. TextEdit has to be opened, not only started.
- A Mac at GitHub starts with the network's clock turned off. `clock-sample.txt` has what the main thread did, and "Main Thread" in it is what counts.
- The emulator is slow. A few seconds late is not a bug. The history says what was really counted: `used $ONE`.

Only on the owner's devices: how faint the timer is on a real screen, how Samsung treats an app in the background for days, a real call during a break, and the notice while the Mac's screen is full.
