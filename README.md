# ZoomCraft

**My free Android magnifier for people with low vision.** I am [ZeroDot1](https://github.com/ZeroDot1), a security researcher and the developer of ZoomCraft. I want to make letters, packaging and price labels easier to read with a phone. The app works offline without an account or advertising.

[Website](https://zerodot1.github.io/ZoomCraft/) · [Download the latest signed APK](https://github.com/ZeroDot1/ZoomCraft/releases/latest/download/ZoomCraft.apk) · [Deutsch](README.de.md)

## Requirements and installation

You need Android 17 or newer and a camera. I deliberately set this platform minimum because optional network sharing exposes camera and microphone controls. A recent Android baseline reduces risks associated with older platforms. Keep your device’s security updates current too.

Download the signed `ZoomCraft.apk` from the latest GitHub release. The file ending in `-unsigned` cannot be installed directly. You can check `SHA256SUMS.txt` and the certificate with `apksigner verify --print-certs ZoomCraft.apk`. My GitHub certificate SHA-256 fingerprint is `3ef2515babadc6c650e303e415d1760f906c67b0a4041b811b6153349fb3d4c1`. Updates require the same signing source. The [installation guide](https://zerodot1.github.io/ZoomCraft/install.html) covers permissions and failures. F-Droid inclusion has been requested.

## Using the magnifier

1. Allow camera access and hold the phone above the text. Use **Focus centre** or tap the text.
2. Adjust zoom and choose a comfortable view under **Filters**. The [filter guide](https://zerodot1.github.io/ZoomCraft/filters.html) explains all 22 views.
3. Use **Freeze frame** to read at your own pace. **Save image** freezes the live view if needed and stores the filtered preview as PNG in Pictures/ZoomCraft.
4. Enlarge controls in the menu. TalkBack supports labelled controls. Assign ZoomCraft an Android accessibility shortcut for quick access.

![Filter selection](docs/screens/en-filters.png)

See the [user guide](https://zerodot1.github.io/ZoomCraft/guide.html) for more detail.

The hamburger menu opens **Settings** for camera, zoom, filters, orientation, control size and optional zoom haptics. **Reading tools** are also directly accessible. Adjust the reading window and save profiles for books, invoices and price labels.

Open Filters from the hamburger menu to select a filter. Info → Device diagnostics reports the camera target, measured rendering rate, last network frame size and Android thermal status. Measurements are local and are refreshed on request.

The Info page groups version, accessibility, device diagnostics, project links and privacy into separate sections. Navigation uses consistent, scalable buttons.

## Reading on a larger screen

Place the phone on a stand for longer documents and open the web interface on your LAN. Choose camera, microphone, both or neither on the phone. The default microphone is preselected and remains off until enabled.

**Security boundary:** The LAN service uses HTTP and WebSocket without encryption or authentication. Other network participants can view and control shared sources and activate a permitted microphone. Use a trusted network, never forward port 8765 to the internet and stop the server on the phone afterwards.

| Path | Content | Requirement |
|---|---|---|
| `/stream` | Motion JPEG | Camera |
| `/audio.wav` | Mono PCM, 16 bit, 16/44.1/48 kHz | Microphone active |
| `/live.mkv` | JPEG and PCM | Both active |

Copy the full address from the web interface into VLC or use `mpv "URL"`. See the [large-screen guide](https://zerodot1.github.io/ZoomCraft/lan.html).

## My motivation and field use

I believe electronic magnifiers paid for by German health insurers are far too expensive. I want to offer people with low vision a free reading aid. I used ZoomCraft to read a supermarket price label in a real shopping session. The [field report](https://zerodot1.github.io/ZoomCraft/supermarket.html) shows the view at 6.4× magnification.

## Technology and development

- [Changelog](CHANGELOG.md)

- [Technical details and security boundaries](https://zerodot1.github.io/ZoomCraft/technical.html)
- [Development, verification and release handbook](HANDBOOK.md)
- [AGPL-3.0-or-later license](LICENSE)

Build with Java 17, Android SDK 37.2 and Build Tools 37.0.0. The Gradle wrapper is included.

```sh
./gradlew assembleDebug assembleRelease lintDebug
python3 tests/check_assets.py
python3 tests/check_site_links.py
```

The version lives in `VERSION`. Increasing it on main triggers a signed GitHub release after checks pass.

## Contact and support

I welcome [issues](https://github.com/ZeroDot1/ZoomCraft/issues), [pull requests](https://github.com/ZeroDot1/ZoomCraft/pulls) and [donations](https://www.amazon.de/hz/wishlist/ls/WRMQJT0MKFEL/). For bug reports, include the device, Android version, screen reader and reproduction steps. Please keep private images and network addresses out of reports.
