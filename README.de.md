# ZoomCraft

**Meine kostenlose Android-Lupe für Menschen mit Sehbehinderung.** Ich bin [ZeroDot1](https://github.com/ZeroDot1), Sicherheitsforscher und Entwickler von ZoomCraft. Ich möchte das Lesen von Briefen, Verpackungen und Preisschildern mit dem Smartphone erleichtern. Die App funktioniert offline und benötigt weder Konto noch Werbung.

[Webseite](https://zerodot1.github.io/ZoomCraft/de.html) · [Aktuelle signierte APK herunterladen](https://github.com/ZeroDot1/ZoomCraft/releases/latest/download/ZoomCraft.apk) · [English](README.md)

## Voraussetzungen und Installation

Du benötigst Android 17 oder neuer und eine Kamera. Ich beschränke die App bewusst auf diese Plattform, weil die optionale Netzwerkfunktion Zugriff auf freigegebene Kamera- und Mikrofonsteuerungen ermöglicht. Ein aktueller Android-Stand reduziert Risiken älterer Plattformen. Halte auch dein Gerät mit Sicherheitsupdates aktuell.

Lade die signierte `ZoomCraft.apk` aus dem neuesten GitHub-Release herunter. Die Datei mit `-unsigned` lässt sich nicht direkt installieren. Prüfe bei Bedarf `SHA256SUMS.txt` und das Zertifikat mit `apksigner verify --print-certs ZoomCraft.apk`. Der SHA-256-Fingerabdruck meines GitHub-Zertifikats lautet `3ef2515babadc6c650e303e415d1760f906c67b0a4041b811b6153349fb3d4c1`. Updates benötigen dieselbe Signaturquelle. Die [Installationsanleitung](https://zerodot1.github.io/ZoomCraft/installation.html) erklärt Berechtigungen und mögliche Fehler. Die F-Droid-Aufnahme ist beantragt.

## Die Lupe bedienen

1. Erlaube den Kamerazugriff und halte das Telefon über den Text. Nutze **Mitte fokussieren** oder tippe auf den Text.
2. Stelle den Zoom ein und wähle unter **Filter** eine angenehme Ansicht. Die [Filterübersicht](https://zerodot1.github.io/ZoomCraft/filter.html) erklärt alle 22 Ansichten.
3. Mit **Standbild** kannst du in Ruhe lesen. **Bild speichern** hält bei Bedarf das Livebild fest und legt das gefilterte Bild als PNG unter Pictures/ZoomCraft ab.
4. Über das Menü kannst du die Bedienelemente stufenlos vergrößern. TalkBack unterstützt beschriftete Bedienelemente. Weise ZoomCraft in den Android-Bedienungshilfen einem Kurzbefehl zu, um die Lupe schnell zu öffnen.

![Filterauswahl](docs/screens/de-filters.png)

Mehr zur Bedienung steht in der [Anleitung](https://zerodot1.github.io/ZoomCraft/anleitung.html).

Die **Einstellungen** im Hamburgermenü bündeln Kamera, Zoom, Filter, Ausrichtung, Bediengröße und haptisches Zoomfeedback. Die **Lesewerkzeuge** sind auch direkt erreichbar. Über das Lesefenster und gespeicherte Profile lässt sich die Darstellung an Bücher, Rechnungen und Preisschilder anpassen.

Der Filterzugang an der Lupe öffnet die Filter direkt. Unter Info → Gerätediagnose stehen Kamera-Zielauflösung, gemessene Bildrate, letzte Netzwerkbildgröße und Android-Temperaturstatus. Die Werte bleiben lokal und lassen sich aktualisieren.

Die Info-Seite gliedert Version, Bedienungshilfen, Gerätediagnose, Projektlinks und Datenschutz in eigene Bereiche. Die Navigation verwendet einheitliche, skalierbare Schaltflächen.

## Am großen Bildschirm lesen

Für längere Dokumente kannst du das Smartphone auf einen Ständer setzen und die Weboberfläche im lokalen Netz öffnen. Wähle am Telefon Kamera, Mikrofon, beide oder keine Quelle. Das Standardmikrofon ist vorausgewählt und bleibt bis zur Freigabe ausgeschaltet.

**Sicherheitsgrenze:** Der LAN-Dienst verwendet HTTP und WebSocket ohne Verschlüsselung oder Anmeldung. Andere Teilnehmer im selben Netz können freigegebene Quellen ansehen, steuern und ein erlaubtes Mikrofon einschalten. Nutze ein vertrauenswürdiges Netz, leite Port 8765 niemals ins Internet weiter und stoppe den Server am Telefon nach Gebrauch.

| Pfad | Inhalt | Voraussetzung |
|---|---|---|
| `/stream` | Motion JPEG | Kamera |
| `/audio.wav` | Mono-PCM, 16 Bit, 16/44,1/48 kHz | Mikrofon aktiv |
| `/live.mkv` | JPEG und PCM | Beide aktiv |

Kopiere die vollständige Adresse aus der Weboberfläche in VLC oder nutze `mpv "URL"`. Einzelheiten stehen in der [Großbild-Anleitung](https://zerodot1.github.io/ZoomCraft/grossbild.html).

## Meine Motivation und Praxiseinsatz

Ich halte die Preise elektronischer Lupen, die deutsche Krankenkassen bezahlen, für viel zu hoch. Ich möchte Menschen mit Sehbehinderung eine kostenlose Möglichkeit geben, selbstständig zu lesen. Ich habe ZoomCraft auch im Supermarkt beim Lesen eines Preisschilds eingesetzt. Der [Praxisbericht](https://zerodot1.github.io/ZoomCraft/supermarkt.html) zeigt die Aufnahme bei 6,4-facher Vergrößerung.

## Technik und Entwicklung

- [Änderungsprotokoll](CHANGELOG.md)

- [Technische Daten und Sicherheitsgrenzen](https://zerodot1.github.io/ZoomCraft/technik.html)
- [Handbuch für Entwicklung, Prüfungen und Releases](HANDBUCH.md)
- [Lizenz AGPL-3.0-or-later](LICENSE)

Zum Bauen benötigst du Java 17, Android SDK 37.2 und Build Tools 37.0.0. Der Gradle-Wrapper ist enthalten.

```sh
./gradlew assembleDebug assembleRelease lintDebug
python3 tests/check_assets.py
python3 tests/check_site_links.py
```

Die Versionsnummer steht in `VERSION`. Ein höherer Wert auf main löst nach erfolgreichen Prüfungen das signierte GitHub-Release aus.

## Kontakt und Unterstützung

Ich freue mich über [Issues](https://github.com/ZeroDot1/ZoomCraft/issues), [Pull Requests](https://github.com/ZeroDot1/ZoomCraft/pulls) und [Spenden](https://www.amazon.de/hz/wishlist/ls/WRMQJT0MKFEL/). Bei Fehlerberichten helfen Gerät, Android-Version, Screenreader und Schritte zur Reproduktion. Bitte keine privaten Bilder oder Netzwerkadressen veröffentlichen.
