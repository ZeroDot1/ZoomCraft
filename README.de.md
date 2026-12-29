# ZoomCraft
## Praxiseinsatz im Supermarkt

ZoomCraft wurde im echten Supermarkt zum Lesen von Etiketten und Preisschildern eingesetzt. Die [Praxisaufnahme](docs/screens/supermarket.jpg) zeigt ein Angebotsschild bei 6,4-facher Vergrößerung. Über Androids Bedienungshilfe-Kurzbefehl lässt sich die Lupe schnell öffnen. Die Position der Schaltfläche hängt vom Gerät ab. Mehr dazu steht im [Praxisbericht](docs/supermarkt.html).


[Webseite](https://zerodot1.github.io/ZoomCraft/de.html) · [APK](https://github.com/ZeroDot1/ZoomCraft/releases/latest/download/ZoomCraft.apk)

[English](README.md) · [Anleitung](docs/de.html) · [Technik und Prüfungen](HANDBUCH.md) · [Lizenz](LICENSE)

**Kostenlose Android-Lupe für Menschen mit Sehbehinderung, entwickelt von [ZeroDot1](https://github.com/ZeroDot1).** Lies unterwegs ein Etikett, halte einen Brief als Standbild fest oder nutze dein Smartphone mit Halterung und großem Monitor als Bildschirmlesegerät.

Ab Android 17 · Deutsch und Englisch · AGPL-3.0-or-later · In Vorbereitung für F-Droid

<p>
<img src="docs/screens/de-filters.png" width="230" alt="Kontrastfilter mit Farbproben">
<img src="docs/screens/de-menu.png" width="230" alt="Navigation, Größenregler und Bedienungshilfen">
<img src="docs/screens/de-server.png" width="230" alt="Ausgeschalteter Server mit getrennter Kamera- und Mikrofonfreigabe">
</p>

## Sicherheit und Mindestversion Android 17

ZoomCraft setzt bewusst Android 17 oder neuer voraus. Der Entwickler ZeroDot1 ist Sicherheitsforscher und hat eine aktuelle Plattform als Mindestvoraussetzung gewählt, um Risiken älterer Android-Versionen und ihrer Sicherheitsgrenzen zu reduzieren. Das ist besonders wichtig, weil der optionale LAN-Server Kamera- und Mikrofonsteuerung für andere Geräte bereitstellt.

Die Mindestversion garantiert keine Sicherheit. Installiere aktuelle Sicherheitsupdates und nutze ein vertrauenswürdiges privates Netz. Der LAN-Dienst verwendet unverschlüsseltes HTTP und WebSocket ohne Anmeldung. Alle im selben Netz können auf freigegebene Quellen und Steuerungen zugreifen. Stoppe den Server nach der Nutzung und leite den Port niemals ins Internet weiter.

## Erste Schritte

1. Erlaube den Kamerazugriff. Halte das Telefon über den Text und wähle **Mitte fokussieren** oder tippe auf ein Wort. Vergrößere den Abstand etwas, wenn die Schrift unscharf bleibt.
2. Vergrößere mit dem **Zoomregler** oder mit zwei Fingern. Unter **Filter** findest du 22 Ansichten, darunter Original, Negativ, Farbkontraste und Kantendarstellungen.
3. Wähle **Standbild** und vergrößere den Ausschnitt mit dem Regler. Verschiebe ihn durch Ziehen oder über die TalkBack-Aktionen des Zoomreglers. **PNG speichern** legt das vollständige Standbild mit aktivem Filter verlustfrei unter **Pictures/ZoomCraft** ab. **Livebild** setzt die Vorschau fort.
4. Im Menü kannst du die **Größe der Bedienelemente** von kompakt bis 250 % einstellen. Auch die Android-Schriftgröße wirkt sich aus. Mit TalkBack wechselst du per Wischgeste zwischen beschrifteten Elementen und aktivierst sie per Doppeltipp.

Öffne im Menü **Bedienungshilfen** und weise ZoomCraft der Android-Bedienungshilfen-Taste zu. Die Position hängt von Navigationsart und Gerät ab. Alternativ kannst du die ZoomCraft-Kachel zu den Schnelleinstellungen hinzufügen. ZoomCraft benötigt keinen Zugriff auf Inhalte anderer Apps.

## Am großen Bildschirm lesen

**Nur in einem vertrauenswürdigen LAN verwenden.** Der Server arbeitet ohne Passwort und Verschlüsselung. Alle im LAN können das freigegebene Bild sehen und steuern sowie ein freigegebenes Mikrofon einschalten und mithören. Empfänger können die Übertragung aufzeichnen. Das Schließen des Browsers oder Verlassen der App beendet die Freigabe nicht.

Öffne **Server**, wähle Kamera, Mikrofon, beides oder keine Quelle. Das Android-Standardmikrofon ist vorausgewählt. Bei Bedarf kannst du vor dem Start einen anderen Eingang wählen. Wähle automatische Ausrichtung, Hoch- oder Querformat. Starte den Server und öffne die kopierte Adresse auf dem anderen Gerät. Dazu brauchst du kein Internet. **Mikrofon** gilt für alle. **Hier mithören** betrifft nur die Wiedergabe in diesem Browser-Tab. Zum Widerrufen stoppe den Server am Telefon oder über die Benachrichtigung.

| Adressende | Inhalt | Voraussetzung |
|---|---|---|
| `/stream` | Motion JPEG | Kamera |
| `/audio.wav` | Mono-PCM, 16 kHz, 16 Bit | Aktives Mikrofon |
| `/live.mkv` | Motion JPEG und PCM | Beide aktiv |

Kopiere die vollständige Adresse aus der Weboberfläche in VLC unter **Netzwerkstream öffnen** oder nutze `mpv "URL"`. Öffne den gemeinsamen Stream nach dem Wiedereinschalten des Mikrofons erneut. Das [Handbuch](HANDBUCH.md) beschreibt bekannte Einschränkungen.

## Bauen und mitmachen

Bei einer höheren Nummer in `VERSION` auf main veröffentlicht GitHub Actions nach erfolgreichem Build eine [signierte APK](https://github.com/ZeroDot1/ZoomCraft/releases) und Prüfsummen. Installiere nur die Datei ohne `-unsigned`. Für Updates muss die Signatur zur vorhandenen Installation passen.

Es gibt noch keine öffentliche F-Droid-Version. Öffne das Verzeichnis in Android Studio oder verwende Java 17 mit SDK-Plattform 37.2 und Build Tools 37.0.0.

```sh
./gradlew assembleDebug assembleRelease lintDebug
python3 tests/check_assets.py
```

[Veröffentlichung](HANDBUCH.md#freigabe) · [Datenschutz](HANDBUCH.md#datenschutz) · [Prüfprotokoll](HANDBUCH.md#prüfungen)

[Issues](https://github.com/ZeroDot1/ZoomCraft/issues), [Pull Requests](https://github.com/ZeroDot1/ZoomCraft/pulls) und Rückmeldungen zur Bedienbarkeit sind willkommen. Bitte nenne Gerät, Android-Version, Screenreader und Schritte zum Nachstellen. Lass private Bilder, Aufnahmen und Adressen weg. [Spenden](https://www.amazon.de/hz/wishlist/ls/WRMQJT0MKFEL/)

[Filterhandbuch](https://zerodot1.github.io/ZoomCraft/filter.html) erklärt alle 22 Ansichten einschließlich der experimentellen Farbkontrast-Hilfen.
