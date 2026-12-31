# Goose server

Passes history and settings between one person's devices. It runs on the owner's Cloudflare account as one Durable Object, `Home`.

It does not know the rules. Each device gets everything that happened everywhere and works out by itself what is open, with the same `rules` as before. Use at the same moment on two devices counts once, because the rules join overlaps.

```sh
npm ci
npm test         # two pretend devices against the real thing, on this computer
npm run check    # types
```

## Putting it on Cloudflare

GitHub does it, after the tests, whenever something in this folder changes on `main`. It needs three secrets, and does nothing without them. `scripts/server.sh` sets them:

- `CLOUDFLARE_API_TOKEN`, made with the template *Edit Cloudflare Workers*
- `CLOUDFLARE_ACCOUNT_ID`
- `SERVER_KEY`, which becomes the server's `KEY`

The logs of a public repo are public, so the server's address is left out of them.

## Joining

`POST /join` with `{name, kind, key}` or `{name, kind, code}`, where `kind` is `phone` or `mac`. The answer is `{device, token}`. Every other request carries `Authorization: Bearer <token>`.

- `code` comes from `POST /code`: `{code, until}`. It works once, for five minutes, and five wrong guesses use it up. A new one replaces it. As a link: `https://<server>/join#code=<code>`, which a phone opens as `goose://join?server=<address>&code=<code>`.
- A device that is in can ask for a code with its token. Before there is one, `{key}` does it, with the server's `KEY`. That is what the page `https://<server>/join#key=<key>` does, which `scripts/server.sh` opens on the owner's computer. The key is after the `#`, so it is not in the address that the server gets.
- `key` instead of `code` lets a device in too. Phones up to 0.4.0 scanned that.

`GET /devices` answers `{you, devices}`. `DELETE /devices/<id>` takes one out. Its history stays, because losing it would give time back.

## Old apps

The server updates by itself and the apps do not, so it has to keep working with apps from before. Every request says how the app talks to it, as `Goose-Speaks: 1`. Without it, it is 1.

- Something new that an old app can ignore needs no new number.
- When an old app would get something wrong, the number goes up in the apps. `OLDEST` in `src/index.ts` follows once the phone and the Mac both have a release with it.
- An app that is older than `OLDEST` gets a 426 for everything but leaving. It keeps its limits, says that it has to be updated, and sends what it missed after that.

Before a change goes to Cloudflare, GitHub tests it with the last released phone and Mac too.

## Rows

Everything that is shared is a row: `{kind, id, at, body}`. `at` is when it changed. `body` is null once it is removed. What comes back also has `seq` and `device`.

| kind | body | when two versions meet |
| --- | --- | --- |
| `used` | `app, start, stop` | it only grows |
| `session` | `task, start, stop` | the earliest `stop` counts |
| `run` | `session, start, stop` | the earliest `stop` counts |
| `pass` | `start, stop` | the earliest `stop` counts |
| `rest` | `start, stop, length` | the earliest `stop` counts |
| `shut` | `group, start, stop` | written once |
| `stop` | `app, start` | written once |
| `edit` | `start, before, after, waits, closed, closed_at` | written once |
| `task` | `title, next, minutes, goal, place, done` | the latest `at` wins |
| `app` | `name, icon` | the latest `at` wins |
| `config` | `list: [{from, config}]` | see below |

`rest` is a break after focus. `stop` is when it is meant to end, or did, at most four hours after `start`. `length` is how long it was meant to be. As long as `stop` is `start` and `length` together, nobody ended it: it goes on being shown when its time is over, until somebody starts focus or stops it. Then `stop` is set to that moment, or to just before the end when that is over already. `shut` is a group somebody closed until `stop`, at most a day later. It cannot be taken back. To close it longer, another one is written. Apps that do not know these two ignore them.

Bodies have the columns of the same table in `Db.kt`, and `config` is written as `Codec.kt` does. Only a `task` or an `app` can be removed.

In each `config`, `sorted` are the apps that may stay in a group with everything in it, because somebody was asked and said so. It is left out when there are none. An app from before does not know it and drops it when it changes the settings, and then those apps are asked about again.

`night` is what closes in the evening: `{on, closes, from}`, with `from` in milliseconds since the midnight before, up to 27 hours and 45 minutes. It is left out until somebody sets it. An app from before does not know it and drops it when it changes the settings, which would open what is closed. So an app that has it and gets settings without it keeps its own, and sends them again. That needs no new number.

`rest` in the settings is how long a break is, in milliseconds. It is left out until somebody sets it, and is five minutes then. For an app from before it the same goes as for `night`.

**Settings** are one row with the id `config`. Send `was`, the `seq` of the version you changed, or 0 for the first. If another device was quicker the row is refused with `changed`, and the newer version is in the same answer. Make the change again on top of it, so that what is looser still waits until 04:00.

**Apps** have an id that starts with the device's: `<device>:<app>`. An app is an Android package, `mac:<bundle id>`, or `site:<host>`. A website that has an Android app is always recorded as that app, on the Mac too (`Sites.kt`). `icon` is the SHA-256 of a PNG of at most 64 KB. `PUT /icons/<sha256>` keeps it and `GET /icons/<sha256>` gives it back.

## Syncing

`POST /sync` with `{since, rows}` sends and receives in one go.

- `since` is the `seq` of the last answer, or 0. `rows` holds up to 500 changes.
- The answer is `{now, seq, rows, more, refused}`. Keep `seq` for next time. When `more` is true, ask again.
- Take over every row in the answer, also ones you sent. Those are there because another version won. `config` always comes back, because you need its `seq`.
- `refused` lists `{kind, id, why}`: `bad` makes no sense or is over 64 KB (1 MB for the settings), `clock` is from the future, `changed` is about settings, `theirs` is an app of another device. The other rows were kept.
- `now` is the server's clock. Turn your times into it before sending. A minute of difference is fine.

A 401 means the device was taken out.

`GET /live` is the same over a websocket: send `{re, since, rows}` and get the same answer with your `re`. When another device changed something, `{seq}` arrives, and it is time to ask. Send `ping` to keep it open. It closes with 4000 when the device connected again, 4001 when it was taken out, and 4002 when it could not read a message.

## What it costs

It is made to stay inside Cloudflare's free plan: 100,000 requests and 100,000 written rows a day, at the end of 2026. Send a use that is still going every 10 seconds at most. Even all day long that is far below the limit.
