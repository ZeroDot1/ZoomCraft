# Changelog

All notable changes to ZoomCraft are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versions use the four-part Android version scheme defined in `VERSION`.

Historical entries include the original English commit titles.

## [Unreleased]

## [0.0.2.12] - 2027-01-01

### Changed

- Place sharing controls below the homepage download and guide buttons in both languages and add local Facebook, Instagram and Telegram buttons.
- Prioritize field-report images, serve responsive supermarket screenshots, and reduce noncritical navigation and gallery request priority across both website languages.
- Limit generated website Tailwind utilities to the classes used by the pages, removing unused filter properties from the render-blocking stylesheet.
- Serve responsive WebP gallery screenshots on the English and German homepages while retaining full-resolution image links.

### Fixed

- Make sharing discoverable from the mobile menu and wait for Pages artifact visibility before deployment, with a deployment retry.
- Synchronize LAN fullscreen exit and keyboard focus, and add optional touch-safe auto-hiding controls.

### Added

- Add supported Camera2 noise-reduction preferences and lighting-adaptive sharp-text filtering with a manual override in the app and LAN viewer.

- Document the tested Obtainium installation and update steps in English and German.

- Add bilingual, local-icon sharing controls for Bluesky, X, WhatsApp, Signal, Mastodon, LinkedIn and Spoutible, with copy and manual fallbacks.
- Add English GitHub issue forms for bugs, feature requests, accessibility barriers and documentation feedback. Allow blank issues.

## [0.0.2.11] - 2026-12-31

### Added

- Prefetch same-origin project pages on navigation intent with low priority, bounded concurrency and data-saving opt-outs.
- Add a Chrome website regression suite for both languages, responsive widths and all 22 preview filters.
- Test real stalled socket writers with bounded receive windows and synthetic high-detail frames.
- Exercise all four LAN sharing modes, reconnects, frozen and slow clients, format changes and shutdown with synthetic streams.
- Add optional reading-window dimming, accessible five-percent adjustment buttons and a direct Android adjustment shortcut.
- Provide the reading-window controls in English and German in the LAN viewer as well.

### Changed

- Describe the reading-window controls, LAN reconnection and stream verification on the English and German project pages.
- Load the project website scripts as local ES modules and process preview filters in cancellable, yielding batches.
- Describe reading-window controls, LAN retry behavior and the expanded regression tests in both handbooks.
- Document local regression checks, security boundaries and official technical references in both handbooks.

### Fixed

- Encode LAN video only while at least one video or mixed-stream client is connected.
- Release the idle JPEG readback bitmap after encoding finishes, and wait for the first frame when a mixed stream starts.


- Make LAN audio playback resilient to overlapping starts, closed sockets and malformed PCM frames.
- Preserve the LAN viewer language and expose initial toggle and navigation states to assistive technology.
- Keep the LAN navigation within narrow viewports and reduce generated utility CSS.
- Defer decoding and loading of below-the-fold app screenshots.
- Refresh frozen MJPEG frames periodically so disconnected viewers release stream slots, and time out empty streams.
- End audio and mixed streams when the microphone sample rate changes so clients can reconnect with the correct format.
- Bound LAN reconnection retries with exponential backoff, cancel requests on page exit and offer manual reconnection after repeated failures or a terminal response.
- Apply the same timeout to state and camera-list requests without automatically reopening audio.
- Keep the full reading window visible at both position limits in Android and the LAN viewer.
- Coalesce rapid GPU redraw requests from frozen-image controls to avoid redundant renders.
- Remove unused Android string resources reported by lint.
- Disconnect only stalled stream writes, allowing idle frozen images to remain connected.
- Do not report microphone permission denial when permission was granted after the server started.
- Update LAN socket timeouts only before buffered refills while retaining the total request deadline.
- Prevent interrupted microphone reads from cancelling a newer start or device selection.
- Deliver typed status events and resolve them through English and German Android resources, including explicit error severity.
- Close the LAN navigation menu with Escape or an outside pointer action and return focus on Escape.
- Avoid recomputing website filter pixels when only the preview zoom changes.
- Preserve the frozen image zoom and pan when a LAN state poll fails, and stop local audio playback while disconnected.
- Keep keyboard and switch focus inside the Android settings overlay and restore the previous focus on closing.
- Synchronize Android zoom and filter controls when a reading profile is loaded remotely.
- Apply same-origin resource policy and response-hardening headers to audio and mixed streams.
- Preserve buffered WebSocket control frames and reset the socket timeout after upgrading the audio connection.
- Reject duplicate Host/Origin headers, malformed header names and ambiguous HTTP request framing.
- Reject LAN zoom commands above the supported 16× limit and reuse the validation pattern.
- Retry bounded camera recovery when capture session creation or the initial repeating request fails.
- Release the capture session even when stopping repeating requests fails.

### Security

- Restrict LAN viewer scripts to same-origin files and deny unused CSP capabilities.

## [0.0.2.10] - 2026-12-31

### Fixed

- Use white text for headings, controls and status messages in Android, the LAN viewer and the website. Keep links green and underlined.
- Preserve filter swatches and user-selected reading-guide colours.
- Add browser and stylesheet checks for the updated palette.


## [0.0.2.9] - 2026-12-30

### Changed

- Restore green text, links and thin green outlines on black surfaces in the Android app, LAN interface and project website.
- Rebuild the LAN stylesheet with locally compiled Tailwind CSS and organize shared colour tokens and responsive styles.
- Keep filter swatches and reading-guide colours independent of the interface palette.
- Refresh English and German emulator screenshots for the website and F-Droid metadata.

### Added

- Add a local stylesheet build script and checks for offline CSS and the green theme.

## [0.0.2.8] - 2026-12-29

### Changed

- Write the project changelog and release note headings in English.
- Use black controls and neutral outlines throughout the app, LAN interface and project website. Keep colour filters and optional reading guides available.
- Arrange freeze, focus, light and save in one compact row when space and control size allow. Preserve larger layouts when needed.
- Open filters from the menu and give the zoom slider more space.

### Fixed

- Replace bright Android toast messages with dark, screen-reader-accessible in-app feedback.

## [0.0.2.7] - 2026-12-29

### Changed

- Unify navigation button styling and adapt the menu width to the control size.
- Organize Info into accessible sections for the app version, accessibility, device diagnostics, project links and privacy.

## [0.0.2.6] - 2026-12-29

### Added

- Accessible settings page and direct access to reading tools from the menu.
- Optional zoom haptics for pinch gestures and sliders, independently of focus and freeze feedback.
- Adjustable reading window, book, invoice and price-label profiles, automatic contrast, sharpening and lighting warnings.
- Keep freeze, image saving, focus and torch on the magnifier. Saving from live view first freezes the frame. Selecting a filter returns directly to the magnifier.
- Direct filter access on the magnifier and local device diagnostics in Info.
- Optional persistence of frozen zoom and pan.
- Browser smoke tests for responsive layouts, navigation and microphone controls.
- Bilingual changelog and automated release notes.

### Changed

- Scale controls responsively and improve accessibility labels and focus feedback.
- Use an asynchronous LAN viewer module and IndexedDB for local viewer settings.
- Improve camera selection and recovery, GPU readback resolution and frozen-frame rendering.
- Negotiate microphone sample rates and report the actual format.
- Refresh English and German emulator screenshots for the website and F-Droid metadata.
- Update bilingual documentation and technical website details.

### Fixed

- Correct the pinned checkout action in the release job and allow a deliberate retry for an unpublished version.
- Resolve stream watchdog warnings and back off GPU readback under memory pressure.
- Await browser media cleanup and control requests.
- Remove the persistent camera-active label.
- Improve network focus coordinates, camera inventory refresh, stream limits, stalled-client handling and WebSocket control frames.
- End mixed streams when video dimensions change.

## [0.0.2.5] - 2026-12-29

### Added

- Add lime and colour assistance filters with bilingual filter guides (9c971d1)
- Split bilingual site into accessible pages and document supermarket use (7945768)

### Changed

- Update copyright year automatically in all site footers (70cdd46)
- Redesign responsive styling and expand bilingual guides with persistent donation and APK links (e2bc212)

## [0.0.2.4] - 2026-12-28

### Added

- Improve bilingual search visibility and add social preview images (0241d50)

### Fixed

- Align Gradle wrapper with 9.8.1 and release 0.0.2.4 (f63ceff)

## [0.0.2.3] - 2026-12-28

### Fixed

- Keep all stream URLs visible and publish a stable signed APK download for Pages (d75c7e3)

## [0.0.2.2] - 2026-12-28

### Added

- Prepare ZoomCraft offline magnifier, accessible LAN controls and bilingual project site (ca59e9d)

### Changed

- Document signing, installation limits and release recovery in English and German (83b10d4)
- Sign verified GitHub releases on VERSION increases and document installation and builds (5cbbe1b)

### Fixed

- Align LAN video with the preview, restore local PNG export and document technical specifications (e7a2f5e)

[Unreleased]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.10...HEAD
[0.0.2.10]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.9...v0.0.2.10
[0.0.2.9]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.8...v0.0.2.9
[0.0.2.8]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.7...v0.0.2.8
[0.0.2.7]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.6...v0.0.2.7
[0.0.2.6]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.5...v0.0.2.6
[0.0.2.5]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.4...v0.0.2.5
[0.0.2.4]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.3...v0.0.2.4
[0.0.2.3]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.2...v0.0.2.3
[0.0.2.2]: https://github.com/ZeroDot1/ZoomCraft/releases/tag/v0.0.2.2
