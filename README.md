# Goose

A personal focus app for Android. It closes draining apps and websites after a few minutes and makes starting a task one tap.

Websites are closed in browsers whose address bar it knows: Chrome is tested, and Samsung Internet, Firefox, Edge, Brave, Opera and DuckDuckGo should work.

The name is a placeholder. It lives in `app/src/main/res/values/strings.xml` and nowhere else.

## Parts

- `rules` decides whether an app is open or closed, until when, and why. Plain Kotlin, no Android.
- `app` has the accessibility service that sees and covers apps, the stored history, and the screens.

## Install

1. On the phone, signed in to GitHub in the browser, open the latest [release](https://github.com/ka-fuachie/goose/releases/latest) and download `goose.apk`.
2. Open it and allow the browser to install apps.
3. Follow the first run screen. If the accessibility switch is greyed out, that screen shows how to allow it.

On a Samsung phone, also add it to Settings, Battery, Background usage limits, **Never sleeping apps**.

Updates install over the old version and keep your history.

## Build

```sh
./gradlew :rules:test          # the rules
./gradlew :app:installDebug    # onto a connected phone, as a separate app called Goose dev
```

To make a release, push a tag. GitHub tests and builds it, then puts `goose.apk` on a release with the commits since the last one.

```sh
git tag v0.2.0 && git push origin v0.2.0
```

Without a terminal, open [Actions, release](https://github.com/ka-fuachie/goose/actions/workflows/release.yml), press **Run workflow** and type the tag. Every push also leaves the install file under Artifacts on its [build](https://github.com/ka-fuachie/goose/actions/workflows/build.yml).

`app/debug.keystore` signs every build and its password is public. Replace it before sharing the app or making this repo public.

How to work on it is in [AGENTS.md](AGENTS.md).
