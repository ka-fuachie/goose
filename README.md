# Goose

A personal focus app for Android. It closes draining apps after a few minutes and makes starting a task one tap.

The name is a placeholder. It lives in `app/src/main/res/values/strings.xml` and nowhere else.

## Parts

- `rules` decides whether an app is open or closed, until when, and why. Plain Kotlin, no Android.
- `app` has the accessibility service that sees and covers apps, the stored history, and the screens.

## Install

1. On the phone, signed in to GitHub in the browser, open the latest green run of [build](https://github.com/ka-fuachie/goose/actions/workflows/build.yml) and download **goose** under Artifacts.
2. It comes as a zip. Open it in the Files app, extract it, then open `app-release.apk` and allow it to install.
3. Follow the first run screen. If the accessibility switch is greyed out, that screen shows how to allow it.

On a Samsung phone, also add it to Settings, Battery, Background usage limits, **Never sleeping apps**.

Updates install over the old version and keep your history.

## Build

```sh
./gradlew :rules:test          # the rules
./gradlew :app:installDebug    # onto a connected phone, as a separate app called Goose dev
git tag v0.1 && git push --tags   # makes a release with goose.apk on it
```

`app/debug.keystore` signs every build and its password is public. Replace it before sharing the app or making this repo public.

How to work on it is in [AGENTS.md](AGENTS.md).
