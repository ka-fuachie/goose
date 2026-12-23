# Working on this app

Read the [spec](https://claude.ai/artifact/YVjooTNFmbh8RNWEi6Urge) before changing how something behaves, and the [designs](https://claude.ai/artifact/MQ3r3ijYyquGPCVTaFvPW4) before changing how it looks. Both are private to the owner. Ask for the part you need if you cannot open them.

## Where things go

- `rules` answers one question: is this app open, until when, and why. It must not know about Android. Every rule has a test there.
- `app/.../data` keeps what happened. Time left is always worked out from that, never stored.
- `app/.../watch` sees what is on screen. `Watcher` decides, `WatchService` talks to Android.
- `app/.../ui` holds the screens. Each one takes plain data and callbacks, so it can be drawn in a test.

## Things that are easy to break

- Get the time from `core.clock`, not from the system. It ignores a clock changed by hand.
- Change settings through `core.change`. It makes looser changes wait until 04:00.
- The block screen is a normal activity and not something drawn over everything. Anything drawn by an accessibility service sits above incoming calls and alarms.
- Do not change `applicationId`. Android would treat it as a new app and the history would be gone.

## Look

- One serif headline on each screen, Geist for the rest, dots only for time that is running.
- Coral only for what is running now. App icons bring the colour.
- The ruler belongs to focus and nowhere else.
- Icon buttons where the meaning is clear.

## Checks

```sh
./gradlew :rules:test                  # rules
./gradlew :app:testDebugUnitTest       # storage, watcher, and a picture of every screen in app/build/screens
scripts/phone.sh                       # blocking on an emulator, with limits of seconds. Clears the debug app's data.
```

GitHub runs the first two on every push. The phone checks only run when started by hand, because they are slow.
The latest pictures are on the `screens` branch.

## Releases

Only when the owner asks. Push a tag like `v0.2.0`, or start the `release` workflow with the tag if you cannot push tags.

## Commits

Small ones, one change each, in the form `:sparkles: add the app picker`. Emoji from [gitmoji](https://gitmoji.dev).
