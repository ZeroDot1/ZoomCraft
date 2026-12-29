# ZoomCraft
## Real supermarket use

ZoomCraft was used in a real supermarket to read labels and price signs. The [field image](docs/screens/supermarket.jpg) shows an offer label at 6.4× magnification. Android’s accessibility shortcut provides quick access to the magnifier. Button placement depends on the device. Read the [use case](docs/supermarket.html).


[Website](https://zerodot1.github.io/ZoomCraft/) · [APK](https://github.com/ZeroDot1/ZoomCraft/releases/latest/download/ZoomCraft.apk)

[Deutsch](README.de.md) · [User guide](docs/index.html) · [Engineering and verification](HANDBOOK.md) · [License](LICENSE)

**A free Android magnifier for people with low vision, developed by [ZeroDot1](https://github.com/ZeroDot1).** Read a label with your phone, freeze a letter to move closer, or use a stand and a large monitor as a reading station.

Android 17 or newer · English and German · AGPL-3.0-or-later · Preparing for F-Droid

<p>
<img src="docs/screens/en-filters.png" width="230" alt="Contrast filter list with colour samples">
<img src="docs/screens/en-menu.png" width="230" alt="Navigation, control size and accessibility settings">
<img src="docs/screens/en-server.png" width="230" alt="Server off with separate camera and microphone choices">
</p>

## Security and the Android 17 minimum

ZoomCraft deliberately requires Android 17 or newer. As a security researcher, project author ZeroDot1 chose a recent platform baseline to reduce exposure to older Android versions and their security limitations. This is especially relevant because the optional LAN server exposes camera and microphone controls to other devices.

The minimum API does not guarantee a secure device. Install current security updates and use a trusted private network. The LAN service uses unencrypted HTTP and WebSocket without authentication. Anyone on the same network can access enabled sources and controls. Stop the server after use and never forward its port to the internet.

## Start reading

1. Allow camera access. Hold the phone above the page and use **Focus centre** or tap a word. Move back slightly if the camera cannot focus.
2. Use **Zoom** or pinch. Choose **Filters** to try one of 22 views. The original, negative, contrast pairs, edges and new reading filters suit different documents.
3. Choose **Freeze frame** and use the slider to enlarge the image. Drag to pan or use the slider’s TalkBack actions. **Save PNG** writes the complete filtered frame to **Pictures/ZoomCraft** without lossy compression. Choose **Live view** to resume.
4. In the navigation menu, adjust **Control size** from compact to 250%. The Android font scale also applies. With TalkBack, move between labelled controls and double-tap to activate.

To launch directly, open **Accessibility settings** from the menu and assign ZoomCraft to the Android accessibility button. Navigation mode and device software determine where it appears. You can also add the ZoomCraft tile to Quick Settings. ZoomCraft does not request access to the contents of other apps.

## Read on a larger screen

**Use only a trusted LAN.** The server has no password and no encryption. Anyone on the LAN can view and control shared video and turn on or hear a permitted microphone. Recipients can record streams. Closing a tab or leaving the app does not stop sharing.

Open **Server**, choose camera, microphone, both or neither. Android’s default microphone is preselected. You can choose a different input before starting. Select automatic, portrait or landscape output. Start the server and open the copied address on another device. No internet access is required. In the browser, **Microphone** affects everyone. **Listen here** only changes playback in that tab. To revoke access, stop the server on the phone or in its notification.

| Player address suffix | Content | Required |
|---|---|---|
| `/stream` | Motion JPEG | Camera |
| `/audio.wav` | Mono PCM, 16 kHz, 16 bit | Active microphone |
| `/live.mkv` | Motion JPEG and PCM | Both active |

Copy the complete address from the web controls into VLC’s **Open Network Stream** or run `mpv "URL"`. Reopen the mixed stream after switching the microphone back on. See the [technical notes](HANDBOOK.md) for compatibility limits.

## Build and participate

When `VERSION` increases on main, GitHub Actions publishes a [signed APK](https://github.com/ZeroDot1/ZoomCraft/releases) and checksums after a successful build. Install the file without `-unsigned`. Updates require a matching signing certificate.

There is no public F-Droid release yet. Open this directory in Android Studio or use Java 17 with SDK platform 37.2 and Build Tools 37.0.0.

```sh
./gradlew assembleDebug assembleRelease lintDebug
python3 tests/check_assets.py
```

[Build and release instructions](HANDBOOK.md#release) · [Data handling](HANDBOOK.md#privacy) · [Test record](HANDBOOK.md#verification)

[Issues](https://github.com/ZeroDot1/ZoomCraft/issues), [pull requests](https://github.com/ZeroDot1/ZoomCraft/pulls) and accessible design feedback are welcome. Include the phone model, Android version, screen reader and reproduction steps. Omit private images, recordings and addresses. [Donate](https://www.amazon.de/hz/wishlist/ls/WRMQJT0MKFEL/).

The [filter guide](https://zerodot1.github.io/ZoomCraft/filters.html) explains all 22 views, including the experimental colour assistance modes.
