<img src="images/icon.svg" width="96" alt="">

# Goose

A personal focus app for Android and the Mac. It closes draining apps and websites after a few minutes and makes starting a task one tap. Both can share one set of limits.

<p>
  <img src="images/closed.png" width="32%" alt="An app that is closed, with the time until it opens">
  <img src="images/focus.png" width="32%" alt="The focus timer running">
  <img src="images/limits.png" width="32%" alt="Groups of apps with their limits">
</p>

On the phone, websites are closed in browsers whose address bar it knows: Chrome is tested, and Samsung Internet, Firefox, Edge, Brave, Opera and DuckDuckGo should work. On the Mac it is Edge, Chrome, Safari and most others that are made from Chrome. Firefox does not say which page it is on, so there it can only close the whole app.

The name is a placeholder. It lives in `app/src/main/res/values/strings.xml` and `mac/Info.plist`.

## Parts

- `rules` decides whether an app is open or closed, until when, and why. Plain Kotlin, which runs on both.
- `shared` is what else is the same on both: wording, websites, the block page, and everything a Mac knows.
- `app` has the accessibility service that sees and covers apps, the stored history, and the screens.
- `mac` is the Mac app, in Swift. It sees and hides apps, and has the menu bar and windows.
- `server` lets devices share their limits. It is optional, and runs on your own Cloudflare account.

## Install on a phone

1. On the phone, open the latest [release](https://github.com/ka-fuachie/goose/releases/latest) and download `goose.apk`.
2. Open it and allow the browser to install apps.
3. Follow the first run screen. If the accessibility switch is greyed out, that screen shows how to allow it.

On a Samsung phone, also add it to Settings, Battery, Background usage limits, **Never sleeping apps**.

Updates install over the old version and keep your history.

## Install on a Mac

For Macs with an Apple chip and macOS 15 or later. In Terminal:

```sh
curl -fsSL https://raw.githubusercontent.com/ka-fuachie/goose/main/mac/install.sh | bash
```

Goose is then in the menu bar. It opens its settings the first time, where you allow it to ask each browser which page it is on. The same line updates it. It starts with the Mac, and starts again when it is quit. To remove it:

```sh
launchctl bootout gui/$(id -u)/dev.kwabena.goose
rm -r ~/Library/LaunchAgents/dev.kwabena.goose.plist /Applications/Goose.app
```

It is signed, but not by Apple, which costs money. That is why a copy downloaded with a browser does not open, and this one does.

## Share limits between devices

Devices share through a small server of your own, which you set up once. It needs [gh](https://cli.github.com), signed in, and a free Cloudflare account. In Terminal:

```sh
bash <(curl -fsSL https://raw.githubusercontent.com/ka-fuachie/goose/main/scripts/server.sh)
```

It asks for a Cloudflare token, has GitHub put the server there, and opens a page with a code for your first device. Scan it with the camera of the phone, type it in Goose under Devices, or press the button on the page to open Goose on the Mac. For the next device, choose **Add a device** under Devices on one that is in.

After that, time in a group counts on every device together, and focus closes apps on all of them. Run the line again when no device is left to give a code. If this is not your repo, fork it first and put `REPO=you/goose` in front.

## Build

```sh
./gradlew :rules:jvmTest :shared:jvmTest    # the rules and what both share
./gradlew :app:installDebug    # onto a connected phone, as a separate app called Goose dev
mac/build.sh                   # the Mac app, into mac/build. Needs a Mac with Xcode
```

To make a release, open [Actions, release](https://github.com/ka-fuachie/goose/actions/workflows/release.yml) and press **Run workflow**. It sees from the folders that changed whether there is something new for the phone, the Mac, both or neither, and picks the number:

- The middle number is the same on both and goes up when both need the update, like `v0.5.0`.
- The last number is separate. A fix for the Mac is `mac-v0.5.1`, and the phone stays on 0.5.0.

Every release has both `goose.apk` and `goose-mac.zip`, one of them unchanged if nothing was new in it. `scripts/release.sh plan` says what the next one would be. To choose the number yourself, type or push the tag.

Releases are signed with the owner's key, which is in the repo's secrets and nowhere in the code. `scripts/key.sh` made it. `app/debug.keystore` signed everything up to v0.3.0 and is not a secret. It has to stay, because it tells phones with an old version that the new key is fine.

How to work on it is in [AGENTS.md](AGENTS.md).
