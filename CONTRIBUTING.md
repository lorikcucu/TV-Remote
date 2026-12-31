# Contributing

Bug reports and small, focused pull requests are welcome. For a bug, include the TV model, its Android version and,
for a website problem, the WebView version shown on the browser's start page.

Before opening a pull request, run:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

- Your contribution is published under the [MIT License](LICENSE).
- Only add code you wrote, or code whose licence fits with MIT, and list it in [NOTICE.md](NOTICE.md).
- Never commit passwords, keys, tokens or addresses from your own network.

## The code

- `RemoteService`: the accessibility service; receives the phone's messages and acts on them
- `WebServer`, `Pairing`, `Links`: plain Kotlin with no Android code, covered by the unit tests
- `Cursor`: the arrow on screen
- `BrowserActivity`, `Covers`: the built-in browser, its start page and error message
- `App`: the browser's fix for slow videos
- `Look`: the colours of the TV screens; the phone page has the same ones
- `WindowMouse`: clicking and scrolling in the app's own windows, including the pop-ups websites open
- `RemoteMouse`: the TV's own remote as a mouse on web pages
- `Icons`: the icons of the saved pages
- `PageState`, `Bookmarks`, `DesktopSite`, `Zoom`, `Glide`: the browser's plain Kotlin parts, also unit-tested
- `Finger`: taps in other apps, on devices that allow them
- `Opener`: picks the app for a link
- `assets/index.html`: the phone page

## Signed releases

Only the maintainer needs this. Create a key once, outside this folder, and back it up: without it, installed apps
can't be updated. `keytool` asks for the passwords.

```bash
keytool -genkeypair -keystore ../tv-remote.jks -alias tvremote -keyalg RSA -keysize 4096 -validity 10000
```

Then create `keystore.properties` in this folder. Git ignores it.

```properties
storeFile=../tv-remote.jks
storePassword=
keyAlias=tvremote
keyPassword=
```

`./gradlew assembleRelease` now makes a signed APK in `app/build/outputs/apk/release/`. Raise `versionCode` for
every release.
