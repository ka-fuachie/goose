# Joining and sharing

The phone and the Mac share one history and the same settings through the owner's server, so time on one counts on the other.

## What belongs to it

- Joining with a code of eight letters, its QR code or a link. It works once, for five minutes, and always asks first.
- What was used before joining is shared too.
- Time, focus, tasks and settings go across within seconds.
- Without a connection each goes on by itself, says so, and catches up later.
- When the server does not take the settings, or the clock is off, Devices says why this device is not in step. Everything else still goes across.
- An app that is too old for the server says that, and its limits go on.
- Taking a device out waits until 04:00, unless it joined today.

## How somebody gets there

Devices. On the phone it is in Limits, on the Mac at the bottom left. The first device gets its code from the server's page, which `scripts/server.sh` opens, and the next ones from "Add a device".

## Checking it

A server runs next to the app for the check alone. `scripts/mac.mjs` pretends to be the other device.

| | Part | True at the end |
| --- | --- | --- |
| Phone | `share` | time and focus on the Mac close it here, and what was used without a connection arrives later |
| Phone | `demo-join demo-share` | films of joining by typing a code, and of what it looks like together |
| Mac | `share` | `joins`, `time on the phone closes it here`, `the phone hears what was used here`, `hears that it is too old` |

Pictures: `join`, `devices`, `devices-add`, `wall-phone` and `old` on the Mac, `join-devices` and `share-devices` on the phone.

The pretend device, after the part has joined it: `mac use <app> 45`, `mac focus start`, `mac saw <app>` on the phone, and `phone ...` with the same words on the Mac. `saw` asks the server, so it is what was really sent.

A change to the server also needs `(cd server && npm test)`, and `scripts/ci.sh start server $branch`, which tries it with the last released phone and Mac.

## What goes wrong

- The other device is a pretend one. When both sides change, run the part on both.
- Something can look shared because both have the same settings from the start. Ask `saw`, or change something first.
- The page with the first code asks for the key of the server. The checks have a key of their own. The real one never goes into a check, a log or a picture.
- The Mac only knows after a few seconds that the server is away. Wait for it, up to 40 seconds.

- No part here makes the server refuse something, because nobody can pick that much by hand. `LinkTest` does it with the real server, and the picture `devices-stuck` of both apps shows what it looks like.

Only on the owner's devices: his own server at Cloudflare, scanning a code with a camera, and a night of sleep with both.
