# Changelog

All notable changes to ZoomCraft are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versions use the four-part Android version scheme defined in `VERSION`.

Alle wichtigen Änderungen an ZoomCraft werden hier auf Englisch und Deutsch dokumentiert.
Historische Einträge enthalten die ursprünglichen englischen Commit-Titel.

## [Unreleased]

### Added

- Accessible settings page and direct access to reading tools from the menu.  
  Barrierearme Einstellungsseite und direkter Zugriff auf Lesewerkzeuge über das Menü.
- Optional zoom haptics for pinch gestures and sliders, independently of focus and freeze feedback.  
  Optionales haptisches Zoomfeedback bei Zweifingerzoom und Regler, getrennt von Fokus und Standbild.
- Adjustable reading window, book, invoice and price-label profiles, automatic contrast, sharpening and lighting warnings.  
  Einstellbares Lesefenster, Profile für Bücher, Rechnungen und Preisschilder, automatischer Kontrast, Schärfung und Lichtwarnungen.
- Optional persistence of frozen zoom and pan.  
  Optionales Merken von Vergrößerung und Position des Standbilds.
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
- Update bilingual documentation and technical website details.  
  Zweisprachige Dokumentation und technische Website-Angaben aktualisieren.

### Fixed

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

[Unreleased]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.5...HEAD
[0.0.2.5]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.4...v0.0.2.5
[0.0.2.4]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.3...v0.0.2.4
[0.0.2.3]: https://github.com/ZeroDot1/ZoomCraft/compare/v0.0.2.2...v0.0.2.3
[0.0.2.2]: https://github.com/ZeroDot1/ZoomCraft/releases/tag/v0.0.2.2
