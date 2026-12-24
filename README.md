<img src="images/icon.svg" width="96" alt="">

# Goose

A personal focus app for Android. It closes draining apps and websites after a few minutes and makes starting a task one tap.

<p>
  <img src="images/closed.png" width="32%" alt="An app that is closed, with the time until it opens">
  <img src="images/focus.png" width="32%" alt="The focus timer running">
  <img src="images/limits.png" width="32%" alt="Groups of apps with their limits">
</p>

Websites are closed in browsers whose address bar it knows: Chrome is tested, and Samsung Internet, Firefox, Edge, Brave, Opera and DuckDuckGo should work.

The name is a placeholder. It lives in `app/src/main/res/values/strings.xml` and nowhere else.

## Parts

- `rules` decides whether an app is open or closed, until when, and why. Plain Kotlin, no Android.
- `app` has the accessibility service that sees and covers apps, the stored history, and the screens.
- `server` lets devices share their limits. It is optional, and runs on your own Cloudflare account.

## Install

1. On the phone, open the latest [release](https://github.com/ka-fuachie/goose/releases/latest) and download `goose.apk`.
2. Open it and allow the browser to install apps.
3. Follow the first run screen. If the accessibility switch is greyed out, that screen shows how to allow it.

On a Samsung phone, also add it to Settings, Battery, Background usage limits, **Never sleeping apps**.

Updates install over the old version and keep your history.

## Share limits between devices

```sh
scripts/server.sh    # needs gh, signed in, and a free Cloudflare account
```

It asks for a Cloudflare token, has GitHub put the server there, and opens a page with a code to scan with the phone. After that, time in a group counts on every device together, and focus closes apps on all of them. The Mac app is not there yet.

## Build

```sh
./gradlew :rules:test          # the rules
./gradlew :app:installDebug    # onto a connected phone, as a separate app called Goose dev
```

To make a release, push a tag. GitHub tests and builds it, then puts `goose.apk` on a release with the commits since the last one.

```sh
git tag v0.2.0 && git push origin v0.2.0
```

Without a terminal, open [Actions, release](https://github.com/ka-fuachie/goose/actions/workflows/release.yml), press **Run workflow** and type the tag.

Releases are signed with the owner's key, which is in the repo's secrets and nowhere in the code. `scripts/key.sh` made it. `app/debug.keystore` signed everything up to v0.3.0 and is not a secret. It has to stay, because it tells phones with an old version that the new key is fine.

How to work on it is in [AGENTS.md](AGENTS.md).
