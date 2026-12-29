# Changelog

All notable changes to ZoomCraft are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versions use the four-part Android version scheme defined in `VERSION`.

Alle wichtigen Änderungen an ZoomCraft werden hier auf Englisch und Deutsch dokumentiert.
Historische Einträge enthalten die ursprünglichen englischen Commit-Titel.

## [Unreleased]

## [0.0.2.7] - 2026-12-29

### Changed

- Unify navigation button styling and adapt the menu width to the control size.
  Einheitliche Navigationsbuttons und eine an die Bediengröße angepasste Menübreite.
- Organize Info into accessible sections for the app version, accessibility, device diagnostics, project links and privacy.
  Info in barrierearme Bereiche für Version, Bedienungshilfen, Gerätediagnose, Projektlinks und Datenschutz gliedern.

## [0.0.2.6] - 2026-12-29

### Added

- Accessible settings page and direct access to reading tools from the menu.
  Barrierearme Einstellungsseite und direkter Zugriff auf Lesewerkzeuge über das Menü.
- Optional zoom haptics for pinch gestures and sliders, independently of focus and freeze feedback.
  Optionales haptisches Zoomfeedback bei Zweifingerzoom und Regler, getrennt von Fokus und Standbild.
- Adjustable reading window, book, invoice and price-label profiles, automatic contrast, sharpening and lighting warnings.
  Einstellbares Lesefenster, Profile für Bücher, Rechnungen und Preisschilder, automatischer Kontrast, Schärfung und Lichtwarnungen.
- Keep freeze, image saving, focus and torch on the magnifier. Saving from live view first freezes the frame. Selecting a filter returns directly to the magnifier.
  Standbild, Bildspeicherung, Fokus und Licht bleiben an der Lupe. Beim Speichern wird das Livebild bei Bedarf eingefroren. Die Filterauswahl führt direkt zur Lupe zurück.
- Direct filter access on the magnifier and local device diagnostics in Info.
  Direkter Filterzugang an der Lupe und lokale Gerätediagnose unter Info.
- Optional persistence of frozen zoom and pan.
  Optionales Merken von Vergrößerung und Position des Standbilds.
- Browser smoke tests for responsive layouts, navigation and microphone controls.
  Browsertests für flexible Layouts, Navigation und Mikrofonsteuerung.
- Bilingual changelog and automated release notes.
  Zweisprachiges Änderungsprotokoll und automatische Versionshinweise.

### Changed

- Scale controls responsively and improve accessibility labels and focus feedback.
  Bedienelemente flexibel skalieren sowie Beschriftungen und Fokusfeedback verbessern.
- Use an asynchronous LAN viewer module and IndexedDB for local viewer settings.
  Asynchrones LAN-Webmodul und IndexedDB für lokale Einstellungen verwenden.
- Improve camera selection and recovery, GPU readback resolution and frozen-frame rendering.
  Kameraauswahl, Wiederherstellung, GPU-Auflösung und Standbilddarstellung verbessern.
- Negotiate microphone sample rates and report the actual format.
  Mikrofon-Abtastraten aushandeln und das tatsächliche Format melden.
- Refresh English and German emulator screenshots for the website and F-Droid metadata.
  Englische und deutsche Emulator-Screenshots für Website und F-Droid-Metadaten aktualisieren.
- Update bilingual documentation and technical website details.
  Zweisprachige Dokumentation und technische Website-Angaben aktualisieren.

### Fixed

- Correct the pinned checkout action in the release job and allow a deliberate retry for an unpublished version.
  Die festgelegte Checkout-Version im Release-Job korrigieren und eine gezielte Wiederholung für unveröffentlichte Versionen ermöglichen.
- Resolve stream watchdog warnings and back off GPU readback under memory pressure.
  Stream-Watchdog-Warnungen beheben und GPU-Auslesen bei Speichermangel zurückstellen.
- Await browser media cleanup and control requests.
  Medienfreigabe im Browser und Steueranfragen asynchron abschließen.
- Remove the persistent camera-active label.
  Dauerhafte Kameraaktivitätsanzeige entfernen.
- Improve network focus coordinates, camera inventory refresh, stream limits, stalled-client handling and WebSocket control frames.
  Fokuskoordinaten im Netzwerk, Kameraliste, Streamlimits, langsame Verbindungen und WebSocket-Steuerframes verbessern.
- End mixed streams when video dimensions change.
  Gemischte Streams bei geänderten Bildabmessungen beenden.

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

[Unreleased]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.7...HEAD
[0.0.2.7]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.6...v0.0.2.7
[0.0.2.6]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.5...v0.0.2.6
[0.0.2.5]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.4...v0.0.2.5
[0.0.2.4]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.3...v0.0.2.4
[0.0.2.3]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.2...v0.0.2.3
[0.0.2.2]: https://github.com/ZeroDot1/ZoomCraft/releases/tag/v0.0.2.2
