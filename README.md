# Goose

A personal focus app for Android. It closes draining apps after a few minutes and makes starting a task one tap.

The name is a placeholder. It lives in `app/src/main/res/values/strings.xml` and nowhere else.

## Parts

- `rules` decides whether an app is open or closed, until when, and why. Plain Kotlin, no Android.
- `app` has the accessibility service that sees and covers apps, the stored history, and the screens.

## Install

1. Open the latest [release](https://github.com/ka-fuachie/goose/releases) on the phone, signed in to GitHub, and download `goose.apk`.
2. Open it and allow your browser to install apps.
3. Follow the first run screen. If the accessibility switch is greyed out, that screen shows how to allow it.

On a Samsung phone, also add it to Settings, Battery, Background usage limits, **Never sleeping apps**.

Updates install over the old version and keep your history.

## Build

```sh
./gradlew :rules:test          # the rules
./gradlew :app:installDebug    # onto a connected phone, as a separate app called Goose dev
git tag v0.2 && git push --tags   # makes a release
```

`app/debug.keystore` signs every build and its password is public. Replace it before sharing the app or making this repo public.

How to work on it is in [AGENTS.md](AGENTS.md).
