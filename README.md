<p align="center"><img src="docs/images/banner.webp" width="100%" alt="A phone and a TV: a link pasted on the phone opens on the TV, a finger on the touchpad moves the TV's cursor to a play button, and words typed on the phone appear in a search box on the TV"></p>
<h1 align="center">TV Remote</h1>
<p align="center">Your phone becomes the mouse, keyboard and remote of your Android TV. Nothing to install on the phone.</p>
<p align="center"><a href="#set-up">Set up</a> · <a href="#what-the-phone-does">What the phone does</a> · <a href="#the-browser-on-the-tv">The browser on the TV</a> · <a href="#where-clicking-works">Where clicking works</a></p>

![The start page on the TV with nine saved pages and their icons, and in front of it a phone with a link box, a large touchpad, Back and More](docs/images/hero.webp)

Paste a link on your phone and it opens on the TV. Then move the cursor, click, scroll and type, all from the phone's browser. The
TV app hosts the page itself, so there is no phone app, no account and no server. A PC or ADB isn't needed once the app is on the TV.

> **State: 0.3, early.** So far it has been used on one TV, with Android 14, and on an emulator with Android 16. Expect rough edges.

## What the phone does

![Four phone screens: the main page with only a link box, touchpad, Back and More, and the Keyboard, Browser and TV groups that More opens](docs/images/phones.webp)

- **Every day** you only see a link box, a touchpad, **Back** and **More**. One finger moves, a tap clicks, two fingers scroll,
  and holding first drags.
- **Keyboard:** what you type appears in the text field you clicked on the TV, letter by letter. **Hide** covers a password on
  the phone. In TV Remote's browser, the TV's own keyboard stays closed while a phone is connected.
- **Browser:** save a page with ☆, go back and forward, reload, zoom, or ask for the desktop version of a site.
- **TV:** Home, play and pause, volume, and arrows for apps that can't be clicked.

## The browser on the TV

![Two TV screens: choosing a camera from a website's drop-down list with the cursor, and a desktop page with 90% zoom shown in the corner](docs/images/click.webp)

A small browser that uses the TV's own web engine, Android System WebView.

- **You can click everything in it,** including drop-down lists and the messages websites open.
- **The TV's own remote is a mouse too.** On a web page the arrows move the cursor, faster the longer you hold them, and scroll
  at the top and bottom of the screen. OK clicks. In a full-screen video, OK clicks the middle once the cursor has faded out, so
  you can pause without the phone. Some players only show their controls on the first press.
- **The start page** keeps the pages you saved, with their names and icons. It works with the TV's own remote too.
- **Desktop** lays a page out as on a computer, and zoom then works as in a computer's browser. The corner of the TV shows the level.
- **Full screen:** **Esc** or **Back** leaves it. Esc never leaves the page.
- **Fix slow videos** is for TVs, such as some from TCL, where a video drops to about one picture a second while the sound goes on.
  It is off at first; see [Slow videos](#slow-videos).

It has no tabs, downloads or ad blocking, and it does not open a site with an invalid security certificate. If sites look broken,
update Android System WebView in the TV's app store.

| You send | It opens in |
| --- | --- |
| A YouTube video | YouTube |
| A video file (`.mp4`, `.mkv`, `.m3u8`…) | VLC |
| Any other link | TV Remote's browser |
| Other text | A Google search |

### Slow videos

If videos stutter in TV Remote's browser but the sound is fine:

1. Open the browser's start page and choose **Fix slow videos**. It now says **on (after a TV restart)**.
2. Restart the TV: **Settings › System › Restart**, on some TVs under **Device Preferences › About**. Or unplug it for 10 seconds.
3. Open the start page again. **Fix slow videos: on** means it is working.

Closing TV Remote or pressing the power button is not enough, because the app keeps running in the background. Turning the fix off
again needs a restart too. While it is on, 4K videos may look less sharp and HDR may be lost, so leave it off if videos play well.

## Where clicking works

| On the TV | Click, drag, scroll | Arrows, typing, links |
| --- | --- | --- |
| TV Remote's own browser | Yes | Yes |
| Other apps, on a TV with no touchscreen | No | Yes |

Android only lets an app create taps on devices that declare a touchscreen, which most TVs don't. Inside its own window an app needs
no permission, and that is why links open in TV Remote's browser. Hover effects don't work there.

## Set up

You need a TV with Android 13 or newer.

1. Download the APK from [Releases](https://github.com/lorikcucu/TV-Remote/releases/latest), install it on the TV and open
   **TV Remote**.
2. Choose **Open accessibility settings** and turn on **TV Remote**. This lets it show the cursor and press keys for you.
3. Go back to the app and scan its QR code with your phone. The phone is then paired; each PIN works once.

The app starts again by itself with the TV. **Forget paired phones** on the TV removes every phone.

## Your privacy

- No accounts, ads or tracking. TV Remote sends nothing to its author.
- The phone page uses plain HTTP, so use it only on a network you trust: someone able to watch the traffic could see what is typed
  and which pages are open.
- A new phone can only pair while TV Remote shows its PIN on the TV.
- Websites can't start other apps on the TV, and can't use a camera or microphone. They can play protected video without asking,
  which gives them an ID that could recognise the TV.
- Site icons are only stored for pages you save. **Clear browsing data** on the start page signs you out everywhere.

## Build

You need JDK 17 or newer and the Android SDK (platform 37).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK is in `app/build/outputs/apk/debug/`. [CONTRIBUTING.md](CONTRIBUTING.md) explains the code and signed releases, and
[SECURITY.md](SECURITY.md) how to report a security problem.

## Licence

[MIT](LICENSE). [NOTICE.md](NOTICE.md) lists the libraries in the app. The sites in the pictures are made up.
