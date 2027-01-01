# ZoomCraft engineering handbook

[User guide](README.md) · [Deutsch](HANDBUCH.md) · [Source tree](app/src/main/java/org/zerodot1/zoomcraft)

I am ZeroDot1. This handbook documents the architecture, checks and operation of ZoomCraft. The [README](README.md) covers everyday use.

## Architecture

| Component | Responsibility |
|---|---|
| MainActivity | Camera preview, gesture alternatives, labelled buttons, permission requests, filters, settings, clipboard and licence |
| MagnifierTile | Opens the magnifier from Quick Settings. The accessibility shortcut targets MainActivity directly |
| ZoomCraftService | Binds the UI to the engine, manages preferences, foreground notification and LAN session |
| MagnifierEngine | Camera2 IDs, logical and exposed physical cameras, size selection, torch, capture requests and focus |
| GpuRenderer | OpenGL ES 2.0 preview, filter shaders, still image in memory, separate orientation and JPEG worker |
| MicrophoneCapture | Explicit input selection, routing checks and mono PCM blocks |
| LocalControlServer | Bounded HTTP server, browser controls, WebSocket audio and player endpoints |
| LiveMatroska | Multiplexes JPEG and PCM into a live Matroska stream without a file or transcoder |

The app uses platform APIs and Java. The website build is separate. Changing the order of the filter enum changes shader indices. Keep the enum, shader, swatches, localized labels and browser choices synchronized. The original modes retain their indices. Thresholds now have a narrow transition to reduce jagged edges. Additional modes are cyan on black, gold on navy, sharp text and soft negative.

The camera chooses the largest reported format within the memory budget and GPU limits. The budget is 8.3, 3.7 or 2.1 megapixels depending on app memory class. If none fits, the smallest format is tried. JPEG quality 95 targets at most about 30, 15 or 10 frames/s. Busy encoders skip frames. Digital zoom cannot recover detail. Focus, lenses, temperature and throughput vary by device.

## Privacy

The server is off at launch. Local magnification needs no network. Only the Save image button on the phone saves a still image to the gallery. Audio and video are never saved. There are no media logs, ad services, analytics, remote fonts or runtime downloads. A frozen image, the latest encoded frame and audio buffers live in memory. Camera ID, zoom, filter, rotation, mirroring, network orientation, control size and notification prompt state are local preferences. The browser stores its own control size in IndexedDB. A successful start copies the full LAN address including port to the Android clipboard. External project and donation links leave the app only when selected.

| Android permission | Purpose |
|---|---|
| CAMERA | Local preview and optionally shared video |
| RECORD_AUDIO | Capture the selected input when microphone sharing is allowed |
| INTERNET, ACCESS_LOCAL_NETWORK | Listen for browser and player connections on private IPv4 addresses |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_CONNECTED_DEVICE, CHANGE_NETWORK_STATE | Keep a LAN session running, including sessions without media. The app does not change network settings |
| FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE | Continue selected sources in the background |
| POST_NOTIFICATIONS | Show server status and the stop action. If denied, stop in the app |

No accessibility service reads other apps. No storage permission is requested. Android can interrupt foreground work, for example after a force stop. The server does not restart automatically. After an address change, stop and start it again.

### Still images and the default microphone

Save image is always visible. From live view it first freezes the frame. The Live view button resumes the preview. The graphics thread reads the frozen texture before JPEG encoding. The file contains the entire frame at the selected preview resolution with the active filter, rotation and mirroring. Additional digital zoom and pan affect viewing only. Saving does not trigger a new full-sensor photo. A background worker publishes the PNG through MediaStore in Pictures/ZoomCraft. Gallery software may sync this folder according to device settings. The server exposes no save command or gallery access.

The Android default microphone is preselected at startup. Sharing remains off. Capture binds to the first actual input route and stops if the route changes. A different choice only lasts for the current service session.

Browser navigation jumps to each group of controls. On large windows the side panel scrolls independently of the picture. Rotate this view 180°, frozen image zoom and panning affect only the current tab.

## LAN protocol

**No authentication, no encryption.** Use a trusted private network. Binding includes eligible private IPv4 interfaces, potentially including VPNs. Never forward port 8765. Other participants may send commands, record or intercept media, or occupy connections. Host and origin checks do not establish identity. Stopping the server revokes access. Muting the microphone in the browser still permits another client to switch it on if the phone authorized it.

| Method and path | Description |
|---|---|
| GET / | Embedded English/German web UI. The language initially follows the browser |
| GET /icon.svg, /license | Local assets |
| GET /state, /cameras | Current sharing flags and, when video is shared, controls and camera IDs |
| GET /stream | Multipart JPEG. Receivers see the latest frame |
| GET /audio | WebSocket binary PCM for the browser |
| GET /audio.wav | Non-seekable WAV with unknown length, 16/44.1/48 kHz mono signed little-endian 16 bit, as negotiated |
| GET /live.mkv | Live JPEG and PCM tracks, millisecond time base. Requires both sources |
| POST /control | One URL-encoded key/value pair. Exact local HTTP origin required |

Commands are `zoom` (1–16), `cameraId` (listed ID), `filter` (enum name), `freeze`, `torch`, `mic` (booleans), `rotate=90`, `mirror=toggle`, `focus=center` or normalized coordinates, and `layout` (0 follow, 1 portrait, 2 landscape). Video commands require video sharing. Only the phone grants microphone permission. A routing mismatch stops audio. Select the input again after disconnecting hardware.

The server accepts 12 simultaneous connections, 8 KiB request headers, 512-byte control bodies and 40 accepted controls per one-second window. Each listener has a six-block audio queue. Slow consumers can lose audio and video. WAV length warnings are possible. VLC may reject the live Matroska header in its native demultiplexer and then use avformat. Reopen the player after changing aspect ratio or restarting audio. Use the separate streams if the player lacks a compatible decoder.

Settings and reading tools are accessible from the menu. Zoom haptics are independently configurable for pinch and slider input. The browser module lives in assets/web.js and stores viewer preferences asynchronously in IndexedDB.

Open Filters from the hamburger menu. Selecting a filter returns to the magnifier. Info → Device diagnostics reports the camera target, measured rendering rate, last network frame size and Android thermal status. Measurements are local and are refreshed on request.

Optional browser smoke test with Chrome and Node.js 22+: `CHROME=/path/to/chrome bash tests/browser.sh`. It uses a synthetic loopback server and checks responsive widths, menu, language and microphone control.

The camera controls use black backgrounds and neutral outlines. Freeze, focus, light and save share one row when the screen and control size permit. Larger controls retain a multi-row layout. The filter selector is in the menu. In-app messages use a dark surface.

The Info page groups version, accessibility, device diagnostics, project links and privacy into separate sections. Navigation uses consistent, scalable buttons.

The interface uses white text on black surfaces. Links are green and underlined. Filter swatches and user-selected reading guides retain their own colours.

## Local stylesheet build

The website and LAN page use Tailwind CSS compiled locally. Run `npm ci --prefix tools/site` and `npm run build --prefix tools/site` after editing `tools/site/input.css` or `tools/site/lan.css`. The generated website stylesheet and embedded LAN stylesheet are committed. Neither interface loads a CSS CDN or remote fonts. Run `python3 tests/check_styles.py` to check the palette and offline assets.

## Verification

Run the following at the project root. Host tests use synthetic data over loopback. FFmpeg tools are test dependencies only.

```sh
./gradlew clean assembleDebug assembleRelease lintDebug lintRelease
./gradlew :app:dependencies --configuration releaseRuntimeClasspath
python3 tests/check_assets.py
python3 tests/check_seo.py
python3 tests/check_site_links.py
python3 tests/check_styles.py
node tests/site-demo.mjs
bash tests/browser.sh
tests/streams.sh
PLAYERS=yes tests/streams.sh
```

| Check | Observed during development |
|---|---|
| Gradle | Debug and unsigned release assembled. No release runtime dependencies. All four sharing modes were exercised in the emulator. Lint reported two spelling warnings about ZeroDot1 and a touch accessibility warning on the preview. The preview overrides performClick and has separate focus and pan controls. See the generated lint report under app/build/reports |
| Android 17 x86_64 emulator | Launch, camera preview initialization, accessibility intent resolution, language switching, settings and server operation |
| Emulator media probe | A camera stream at 1440 × 1920, mono PCM at 48 kHz and a combined stream were probed in the Android 17 emulator. Device formats can differ |
| Synthetic streams | ffprobe identified the separate and combined tracks. mpv and VLC tested with dummy output. VLC used avformat fallback for Matroska |
| Browser | Chrome at 320, 375, 430, 768 and 1280 CSS pixels. Viewer initialization, responsive widths, reading menu, language and microphone toggle with synthetic loopback media |

Before release, test real devices with front, back and fixed-focus lenses, a disconnected microphone, rotation lock, revoked permissions and all four sharing modes. Test TalkBack, keyboard-only navigation, large system fonts, screen readers in multiple browsers, physical accessibility buttons and prolonged use. Check actual sound, latency and legibility with people with low vision. Emulator and automated tests do not establish accessibility conformance or universal device compatibility.

## Reading window and LAN connection

In the LAN viewer, Full screen opens the camera stage. Use Exit full screen or Escape to return. Auto-hide controls is optional and remembered on this browser. Move the pointer, tap the image or navigate with Tab to reveal the controls. Focused controls remain visible. The first tap on an image with hidden controls only reveals them; a subsequent tap can focus the camera. Reduced-motion preferences are respected.

Enable the reading window in Reading tools. Adjust its position and height with the sliders or labelled step buttons. Dimming outside the window can be switched independently. When enabled, Adjust reading window opens its settings directly from the magnifier. The guides are display aids and do not appear in saved images or network streams.

The LAN viewer retries failed status requests at increasing intervals up to 15 seconds. Automatic retries stop after six failures or a terminal HTTP response. Reconnect starts them again. Leaving the page cancels requests and local audio playback. The browser does not switch the microphone on during reconnection.

`tests/streams.sh` exercises all four sharing modes, reconnects, format changes, disconnected frozen viewers and shutdown with synthetic data. `tests/browser.sh` also checks retry cancellation and reading-window preference persistence. TalkBack and physical-device operation still require manual testing.

### Processing and power use

The camera, GL renderer, JPEG encoder, microphone and LAN requests use separate workers. Android schedules CPU threads across available cores. GL work runs on the GPU through its context, which is owned by the render thread. The app does not force every core to run continuously.

The LAN server requests JPEG encoding only while a video or mixed-stream client is connected. Multiple clients share the encoded frame. The final disconnect clears the cached frame and releases the idle JPEG bitmap after any active encode completes. A mixed stream may wait up to five seconds for its first frame. Camera resolution, JPEG quality and frame-rate selection remain unchanged. Actual power and temperature improvements depend on the device and require physical measurements.

## Security boundary verification

LAN sharing is off by default. Without authentication or encryption, other devices on the reachable network can read and control shared sources. Host and origin checks, connection limits and timeouts mitigate individual risks. They do not protect against other network participants or traffic interception. Do not forward the port. Stop sharing after use.

Local tests cover HTTP framing, WebSocket control frames, stream headers, blocked writes, browser navigation and the filter preview. GPU and microphone changes also need testing on physical hardware. Test results do not establish that the app is free of vulnerabilities.

Technical references include the [Android local network permission guide](https://developer.android.com/privacy-and-security/local-network-permission), the [Camera2 reference](https://developer.android.com/reference/android/hardware/camera2/CameraCaptureSession), and the [HTTP/1.1](https://www.rfc-editor.org/rfc/rfc9112) and [WebSocket](https://www.rfc-editor.org/rfc/rfc6455) RFCs.


### Browser loading and regression checks

The website loads local ES modules and preloads the filter module on preview pages. After a short hover or keyboard focus, navigation may fetch a same-origin HTML page at low priority. Prefetching is limited to two concurrent requests and eight pages per visit. Data-saving and slow-network signals disable it. Leaving the page cancels pending requests. Browser caching determines whether a later navigation reuses the response.

The LAN viewer preloads only its local script. It never speculatively opens camera, audio or control endpoints. Audio starts only after the user selects Listen. The viewer's CSP restricts scripts to the local origin; inline styles remain necessary for the packaged stylesheet and dynamic display settings.

Run `node tests/site-browser.mjs`, `node tests/site-demo.mjs` and `bash tests/browser.sh` for browser regression checks. Chrome or Chromium must be installed. The website suite checks both languages, responsive widths and all 22 preview filters. The LAN suite uses synthetic loopback sources.

## Release

Add a matching section to [CHANGELOG.md](CHANGELOG.md) for every new VERSION. The workflow extracts that section and appends every commit since the previous release tag. Check it with `python3 tools/release-notes.py --check`.

1. Use Java 17, Android SDK platform 37.2, Build Tools 37.0.0, AGP 9.4.1 and the included Gradle wrapper. SDK and build tool provisioning may need internet. With the build cache populated, use Gradle’s `--offline` option.
2. Update only [VERSION](VERSION). Four numbers in the range 0–99 are folded in base 100 to produce the code. Verify it increases. Build and test. Install the debug build with `adb install -r app/build/outputs/apk/debug/app-debug.apk` on a test device.
3. Inspect `app/build/outputs/apk/release/app-release-unsigned.apk`. This is an unsigned build and cannot be installed directly. Never commit signing material. The workflow builds on main and pull requests. Signing for GitHub happens separately in the release job.
4. From a clean release commit run `python3 tools/fdroid.py > /tmp/org.zerodot1.zoomcraft.yml`. Review the draft, its commit hash, licence, category and manual update policy. Store listings and screenshots live under fastlane/metadata/android. Check SDK availability and validate the recipe in fdroiddata before submitting a merge request. No inclusion or reproducible-build verification is implied. [Official submission guide](https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/)

## Automated GitHub releases

If a version-changing push built successfully but publication failed before creating its tag, run **Android Build & Release** on main manually with **Publish the current version** enabled. Existing tags are never overwritten.

A push to main that increases VERSION creates the tag `v<VERSION>` on the tested commit and a GitHub release after checks pass. Do not pre-create the tag. A push with an unchanged version builds test artifacts only. A lower version fails the build. Multiple commits pushed together produce at most one release for the final revision. Run `tests/release.sh` to exercise detection locally.

| File | Purpose |
|---|---|
| `ZoomCraft-<version>.apk` | Signed GitHub build for Android 17 or newer |
| `ZoomCraft-<version>-unsigned.apk` | Unsigned copy for inspection or independent signing |
| `ZoomCraft.apk` | Identical signed copy for direct website downloads |
| `SHA256SUMS.txt` | SHA-256 checksums for all APK files |
| `signature.txt` | Android apksigner verification report |

Download all three APK files and checksums to an empty directory. Run `sha256sum -c SHA256SUMS.txt` and check the signed file with `apksigner verify --print-certs FILE.apk`. The GitHub signing certificate SHA-256 fingerprint is `3ef2515babadc6c650e303e415d1760f906c67b0a4041b811b6153349fb3d4c1`. APK checksums change with updates, while the certificate fingerprint remains stable. F-Droid, debug and personal builds can use different signatures. Uninstalling clears settings.

A manual run of **Android Build & Release** on main verifies signing without tagging or publishing. The test artifact expires after three days. Investigate failures and retry the original run after resolving transient issues. Do not overwrite existing tags.

The PKCS12 key with alias `zoomcraft` and its password are supplied through the Actions secrets `ZOOMCRAFT_KEYSTORE_BASE64` and `ZOOMCRAFT_STORE_PASSWORD`. Only the signing step receives those values. The runner removes its temporary keystore. Review workflow changes and repository write access carefully because authorized workflows can access secrets. Keep separate encrypted backups of the key and password outside the repository. Losing the key can prevent normal updates with the same signature.

## Project website

Open [index.html](docs/index.html) or serve locally with `python3 -m http.server 8000 --bind 127.0.0.1 --directory docs`. Keep both languages aligned. For CSS changes use `npm --prefix tools/site ci --ignore-scripts` followed by `npm --prefix tools/site run build`. Commit the generated docs/site.css. Tailwind is a development tool with its [MIT notice](docs/Tailwind-LICENSE.txt). The static site loads local assets and system fonts only. Named external links are intentional. The LAN interface is packaged separately in app/src/main/assets.

The Pages workflow skips private repositories. After making the repository public, choose **Settings → Pages → GitHub Actions** and run **Publish ZoomCraft website** on main. Subsequent changes to docs on main trigger publication. Only docs is uploaded. Expected URL after deployment is [zeroDot1.github.io/ZoomCraft](https://zerodot1.github.io/ZoomCraft/). Review hosting disclosures and contact details before publishing. [GitHub Pages documentation](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site)

## Real supermarket use

ZoomCraft was used to read a supermarket price label. docs/screens/supermarket.jpg documents 6.4× magnification. The Android accessibility shortcut provides quick access. Other devices and functions require separate testing.

Update shared navigation with `python3 tools/site/navigation.py`. The Pages workflow checks navigation and local links.

## Search and publication

The Pages workflow runs `python3 tests/check_seo.py`. The sitemap is at https://zerodot1.github.io/ZoomCraft/sitemap.xml. After verifying ownership in Google Search Console and Bing Webmaster Tools, I can submit it there. The project-level robots.txt does not control domain-wide crawling. The optional llms.txt provides a summary for language models and does not guarantee inclusion or recommendations.

The camera noise reduction setting defaults to a low-latency mode when supported. Off and high quality are requested only when advertised; unsupported choices fall back to an available low-latency mode or the camera template. High quality can increase latency. The sharp text filter adapts its strength to scene brightness by default. Disable lighting adaptation to use the exact slider value. These settings are available in the LAN viewer as well.
