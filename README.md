# Goose

A personal focus app for Android. It closes draining apps after a few minutes and makes starting a task one tap.

The name is a placeholder. It lives in `app/src/main/res/values/strings.xml` and nowhere else.

## Parts

- `rules` decides whether an app is open or closed, until when, and why. Plain Kotlin, no Android.
- `app` has the accessibility service that sees and covers apps, the stored history, and the screens.

## Build

```sh
./gradlew :rules:test          # the rules
./gradlew :app:assembleDebug   # the app
./gradlew :app:installDebug    # onto a connected phone
```
