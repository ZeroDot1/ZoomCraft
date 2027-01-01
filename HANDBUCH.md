# ZoomCraft – Technik und Betrieb

[Anleitung](README.de.md) · [English](HANDBOOK.md) · [Quellcode](app/src/main/java/org/zerodot1/zoomcraft)

Ich bin ZeroDot1 und dokumentiere hier den Aufbau, die Prüfungen und den Betrieb von ZoomCraft. Die Bedienung erkläre ich in der [README](README.de.md).

## Aufbau

| Komponente | Aufgabe |
|---|---|
| MainActivity | Vorschau, Alternativen zu Gesten, beschriftete Tasten, Berechtigungen, Filter, Einstellungen, Zwischenablage und Lizenz |
| MagnifierTile | Start über die Schnelleinstellungen. Der Bedienungshilfen-Kurzbefehl öffnet direkt die MainActivity |
| ZoomCraftService | Verbindung zwischen Oberfläche und Kamera, Einstellungen, Vordergrunddienst und LAN-Sitzung |
| MagnifierEngine | Camera2-IDs, logische und freigegebene physische Kameras, Auflösung, Licht und Fokus |
| GpuRenderer | Vorschau mit OpenGL ES 2.0, Filter, Standbild im Arbeitsspeicher, eigene Netzwerkausrichtung und JPEG-Kodierung |
| MicrophoneCapture | Auswahl des Eingangs, Prüfung der tatsächlichen Audioquelle und Mono-PCM |
| LocalControlServer | Begrenzter HTTP-Server, Browsersteuerung, WebSocket-Ton und Streams für Player |
| LiveMatroska | Verpackt JPEG und PCM ohne Zwischendatei und ohne erneute Kodierung in einen Matroska-Stream |

Die App nutzt Android und Java. Die Projektseite hat einen separaten Build. Die Reihenfolge der Filter im Java-Enum bestimmt die Indizes im Shader. Enum, Shader, Farbproben, Übersetzungen und Browserauswahl müssen zusammenpassen. Die bisherigen Filter behalten ihre Indizes. Schmale Übergänge an den Schwellenwerten glätten die Kanten. Die Ansichten umfassen auch Limettengrün auf Schwarz sowie experimentelle Farbkontrast-Hilfen für Rot-Grün und Blau-Gelb. Siehe das [Filterhandbuch](https://zerodot1.github.io/ZoomCraft/filter.html).

Die Kamera wählt das größte gemeldete Format innerhalb des Speicherbudgets und der GPU-Grenzen. Das Budget beträgt je nach App-Speicherklasse 8,3, 3,7 oder 2,1 Megapixel. Wenn kein Format passt, wird das kleinste versucht. JPEG-Qualität 95 wird mit etwa 30, 15 oder 10 Bildern/s als Obergrenze angestrebt. Bei hoher Last entfallen Bilder. Digitaler Zoom erzeugt keine neuen Details. Fixfokus, Objektive, Temperatur und Bildrate hängen vom Gerät ab.

## Datenschutz

Der Server ist beim ersten Start aus. Die Lupe funktioniert ohne Netz. Nur die Taste „Bild speichern“ am Smartphone speichert ein Standbild in der Galerie. Ton und Video werden nicht gespeichert. Mediendaten werden nicht protokolliert. Werbung, Analysewerkzeuge, externe Schriftarten und Downloads zur Laufzeit entfallen. Standbild, letztes kodiertes Bild und Audiopuffer liegen im Arbeitsspeicher. Kamera-ID, Zoom, Filter, Drehung, Spiegelung, Netzwerkausrichtung, Bediengröße und der Status der Benachrichtigungsabfrage bleiben in lokalen Einstellungen. Der Browser speichert seine Bediengröße lokal. Nach erfolgreichem Serverstart kopiert die App die vollständige LAN-Adresse samt Port in die Android-Zwischenablage. Externe Projekt- und Spendenlinks öffnen sich nur durch Auswahl.

| Android-Berechtigung | Zweck |
|---|---|
| CAMERA | Lokale Vorschau und optional freigegebenes Bild |
| RECORD_AUDIO | Aufnahme des gewählten Eingangs bei Mikrofonfreigabe |
| INTERNET, ACCESS_LOCAL_NETWORK | Browser und Player über private IPv4-Adressen verbinden |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_CONNECTED_DEVICE, CHANGE_NETWORK_STATE | LAN-Sitzung auch ohne Medien im Vordergrunddienst betreiben. ZoomCraft ändert keine Netzwerkeinstellungen |
| FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE | Freigegebene Quellen im Hintergrund weiterbetreiben |
| POST_NOTIFICATIONS | Serverstatus und Stopp-Taste anzeigen. Bei Ablehnung in der App stoppen |

ZoomCraft liest keine anderen Apps per Bedienungshilfendienst aus und benötigt keine allgemeine Speicherberechtigung. Android kann den Dienst etwa beim erzwungenen Beenden unterbrechen. Er startet dann nicht automatisch neu. Nach einer Änderung der Netzwerkadresse den Server stoppen und neu starten.

### Standbilder und Standardmikrofon

Bild speichern ist direkt an der Lupe sichtbar. Aus der Liveansicht wird zuerst das Bild eingefroren. Mit Livebild setzt du die Vorschau fort. Das Bild wird auf dem Grafik-Thread vor der JPEG-Kodierung ausgelesen. Die Datei enthält das vollständige eingefrorene Kamerabild in der gewählten Vorschauauflösung mit Filter, Drehung und Spiegelung. Die digitale Ausschnittvergrößerung und Verschiebung dienen nur der Ansicht. Es wird keine neue Aufnahme in der maximalen Fotoauflösung des Sensors ausgelöst. Die App schreibt im Hintergrund über MediaStore nach Pictures/ZoomCraft. Die Galerie kann diesen Ordner je nach Systemeinstellungen synchronisieren. Der Server bietet keinen Speicherbefehl und keinen Zugriff auf die Galerie.

Beim Start ist das Android-Standardmikrofon vorausgewählt, die Freigabe bleibt ausgeschaltet. Die Aufnahme bindet sich an den ersten tatsächlich verwendeten Eingang und stoppt bei einem Gerätewechsel. Eine abweichende Auswahl gilt nur für die aktuelle Dienstsitzung.

Im Browser führen die Sprunglinks direkt zu den Bediengruppen. In großen Fenstern scrollt die Seitenleiste unabhängig vom Bild. „Nur hier um 180° drehen“ sowie Vergrößern und Verschieben eines Standbilds wirken ausschließlich im aktuellen Tab.

## LAN-Protokoll

**Ohne Anmeldung und Verschlüsselung.** Nutze nur ein vertrauenswürdiges Netz. Auch VPN-Schnittstellen mit privater IPv4-Adresse können einbezogen sein. Port 8765 nicht weiterleiten. Andere Teilnehmer können Befehle senden, Medien mitschneiden, mithören oder Verbindungen belegen. Die Prüfung von Host und Herkunft identifiziert keine Personen. Ausschalten im Browser lässt die Mikrofonfreigabe bestehen. Zum Widerrufen den Server am Telefon stoppen.

| Methode und Pfad | Funktion |
|---|---|
| GET / | Eingebettete Oberfläche auf Englisch oder Deutsch gemäß Browsersprache |
| GET /icon.svg, /license | Lokales Symbol und Lizenz |
| GET /state, /cameras | Freigaben sowie bei Videofreigabe Einstellungen und Kamera-IDs |
| GET /stream | Fortlaufende JPEG-Bilder, jeweils das neueste Bild |
| GET /audio | Binäre PCM-Daten per WebSocket für den Browser |
| GET /audio.wav | WAV ohne feste Länge, 16/44,1/48 kHz nach Aushandlung, mono, vorzeichenbehaftete 16 Bit, Little Endian |
| GET /live.mkv | JPEG und PCM mit Zeitstempeln in Millisekunden. Beide Quellen erforderlich |
| POST /control | Ein URL-kodiertes Schlüssel-Wert-Paar vom selben lokalen HTTP-Ursprung |

Befehle sind `zoom` (1–16), `cameraId` (angebotene ID), `filter` (Enum-Name), `freeze`, `torch`, `mic` (true oder false), `rotate=90`, `mirror=toggle`, `focus=center` oder normierte Koordinaten und `layout` (0 automatisch, 1 hoch, 2 quer). Bildbefehle setzen eine Kamerafreigabe voraus. Nur das Telefon erteilt die Mikrofonfreigabe. Bei unerwartetem Wechsel der Audioquelle stoppt die Aufnahme. Nach dem Trennen eines Geräts den Eingang neu auswählen.

Grenzen sind zwölf gleichzeitige Verbindungen, 8 KiB pro Anfragekopf, 512 Byte pro Steuerbefehl und 40 akzeptierte Steuerbefehle je Einsekundenfenster. Jeder Hörer hat einen Puffer für sechs Audioblöcke. Bei langsamen Empfängern können Bild und Ton aussetzen. Player können vor der unbekannten WAV-Länge warnen. VLC kann den Matroska-Stream zuerst ablehnen und anschließend mit avformat abspielen. Nach Wechsel des Seitenverhältnisses oder erneutem Aktivieren des Mikrofons den Stream neu öffnen. Bei Kompatibilitätsproblemen getrennte Streams nutzen.

Die Einstellungsseite und die Lesewerkzeuge sind über das Menü erreichbar. Zoom-Vibration ist separat konfigurierbar und gilt für Pinch und Regler. Das Webmodul liegt in assets/web.js. Browser-Einstellungen werden asynchron in IndexedDB gespeichert.

Öffne Filter über das Hamburgermenü. Nach der Auswahl kehrt die App zur Lupe zurück. Unter Info → Gerätediagnose stehen Kamera-Zielauflösung, gemessene Bildrate, letzte Netzwerkbildgröße und Android-Temperaturstatus. Die Werte bleiben lokal und lassen sich aktualisieren.

Optionaler Browsertest mit Chrome und Node.js 22+: `CHROME=/pfad/zu/chrome bash tests/browser.sh`. Er nutzt einen synthetischen lokalen Server und prüft Fensterbreiten, Menü, Sprache und Mikrofonsteuerung.

Die Kamerabedienung nutzt schwarze Flächen und neutrale Umrandungen. Standbild, Fokus, Licht und Speichern teilen sich eine Zeile, sofern Bildschirm und Bediengröße es erlauben. Größere Bedienelemente bleiben mehrzeilig. Die Filterauswahl liegt im Menü. Hinweise in der App erscheinen auf dunklem Hintergrund.

Die Info-Seite gliedert Version, Bedienungshilfen, Gerätediagnose, Projektlinks und Datenschutz in eigene Bereiche. Die Navigation verwendet einheitliche, skalierbare Schaltflächen.

Die Oberfläche verwendet weiße Schrift auf schwarzem Grund. Links sind grün und unterstrichen. Filtervorschauen und selbst gewählte Leselinien behalten ihre Farben.

## Lokaler CSS-Build

Website und LAN-Seite verwenden lokal kompiliertes Tailwind CSS. Nach Änderungen an `tools/site/input.css` oder `tools/site/lan.css` führen `npm ci --prefix tools/site` und `npm run build --prefix tools/site` den Build aus. Das erzeugte Website-CSS und das eingebettete LAN-CSS werden eingecheckt. Beide Oberflächen laden weder ein CSS-CDN noch externe Schriftarten. `python3 tests/check_styles.py` prüft Farbpalette und Offline-Dateien.

## Prüfungen

Im Projektverzeichnis ausführen. Die lokalen Streamtests nutzen synthetische Daten über Loopback. FFmpeg-Werkzeuge werden nur zum Testen gebraucht.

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

| Prüfung | Beobachtung während der Entwicklung |
|---|---|
| Gradle | Debug und unsigniertes Release gebaut. Keine Laufzeitabhängigkeiten im Release. Alle vier Freigabemodi im Emulator erprobt. Zwei Lint-Hinweise zur Schreibweise von ZeroDot1 und einer zur Touch-Bedienung der Vorschau. Die Vorschau überschreibt performClick und hat eigene Tasten für Fokus und Verschieben. Lint-Bericht unter app/build/reports |
| Android-17-Emulator x86_64 | Start, Initialisierung der Kamera, Registrierung der Bedienungshilfe, Sprachwechsel, Einstellungen und Serverbetrieb |
| Medienprüfung im Emulator | Kamerastream mit 1440 × 1920, Mono-PCM mit 48 kHz und gemeinsamer Stream wurden im Android-17-Emulator untersucht. Geräteformate können abweichen |
| Synthetische Streams | ffprobe erkannte getrennte und gemeinsame Spuren. mpv und VLC mit virtueller Ausgabe getestet. VLC nutzte bei Matroska avformat als Rückfall |
| Browser | Chrome mit 320, 375, 430, 768 und 1280 CSS-Pixeln. Weboberfläche, Fensterbreiten, Lesemenü, Sprache und Mikrofontaste mit synthetischen lokalen Daten |

Für weitere Geräteprüfungen echte Geräte mit Front-, Rück- und Fixfokuskameras prüfen. Mikrofon abziehen, Drehung sperren, Berechtigungen entziehen und alle vier Freigabemodi testen. TalkBack, reine Tastaturbedienung, große Systemschrift, Screenreader in verschiedenen Browsern, Bedienungshilfen-Taste am Gerät und Dauerbetrieb prüfen. Ton, Verzögerung und Lesbarkeit mit sehbehinderten Menschen beurteilen. Emulator und automatisierte Tests belegen keine vollständige Barrierefreiheit oder Funktion auf jedem Gerät.

## Lesefenster und LAN-Verbindung

In der LAN-Weboberfläche öffnet Vollbild die Kameraansicht. Mit „Vollbild beenden“ oder Escape kehrst du zurück. Das automatische Ausblenden ist optional und wird im Browser gespeichert. Mausbewegung, Antippen oder Tab blenden die Bedienelemente wieder ein. Fokussierte Elemente bleiben sichtbar. Ein erster Tap bei ausgeblendeter Steuerung blendet diese nur ein. Ein weiterer Tap kann die Kamera fokussieren. Einstellungen zur Bewegungsreduktion werden berücksichtigt.

Unter den Lesewerkzeugen lässt sich das Lesefenster einschalten. Position und Höhe können über Regler oder die beschrifteten Schritt-Tasten eingestellt werden. Die Abdunklung außerhalb des Fensters ist separat schaltbar. Bei aktivem Lesefenster öffnet „Lesefenster anpassen“ die Einstellungen direkt aus der Lupe. Die Markierungen sind nur eine Anzeigehilfe und erscheinen nicht in gespeicherten Bildern oder Netzwerkstreams.

Der LAN-Browser wiederholt fehlgeschlagene Statusabfragen mit steigenden Abständen bis höchstens 15 Sekunden. Nach sechs Fehlern oder einer endgültigen HTTP-Antwort endet die automatische Wiederholung. „Erneut verbinden“ startet sie neu. Beim Verlassen der Seite werden Abfragen und lokale Tonwiedergabe beendet. Der Browser schaltet das Mikrofon bei einer Wiederverbindung nicht selbst ein.

`tests/streams.sh` prüft mit synthetischen Daten alle vier Freigabemodi, Neuverbindungen, Formatwechsel, getrennte Standbild-Zuschauer und das Herunterfahren. `tests/browser.sh` prüft zusätzlich die Wiederholungslogik, Abbruch beim Seitenwechsel und die Speicherung der Lesefenster-Einstellungen. Für TalkBack und die Bedienung auf echten Geräten bleiben manuelle Prüfungen erforderlich.

### Verarbeitung und Energiebedarf

Kamera, GL-Renderer, JPEG-Kodierung, Mikrofon und LAN-Anfragen verwenden getrennte Hintergrund-Threads. Android verteilt CPU-Threads auf verfügbare Kerne. Die GPU verarbeitet GL-Befehle über den Kontext des Render-Threads. Die App erzwingt keine dauerhafte Auslastung aller Kerne.

Der LAN-Server fordert JPEG-Kodierung nur an, solange ein Video- oder Mischstream-Client verbunden ist. Mehrere Clients teilen sich das kodierte Bild. Beim letzten Verbindungsende wird das gepufferte Bild verworfen und die JPEG-Bitmap nach Abschluss laufender Kodierung freigegeben. Ein Mischstream kann bis zu fünf Sekunden auf das erste Bild warten. Kameraauflösung, JPEG-Qualität und Bildratenwahl bleiben unverändert. Die tatsächliche Auswirkung auf Energiebedarf und Temperatur hängt vom Gerät ab und erfordert Messungen am Gerät.

## Prüfung der Sicherheitsgrenzen

Die LAN-Freigabe bleibt standardmäßig aus. Ohne Anmeldung und Verschlüsselung können andere Geräte im erreichbaren Netz freigegebene Quellen steuern und lesen. Host- und Origin-Prüfungen, begrenzte Verbindungen und Zeitlimits reduzieren einzelne Risiken. Sie schützen nicht vor Personen im selben Netz oder vor dem Mitschneiden des Verkehrs. Keine Portweiterleitung einrichten. Nach der Nutzung die Freigabe stoppen.

Die lokalen Tests prüfen unter anderem HTTP-Framing, WebSocket-Kontrollframes, Stream-Header, blockierte Schreibvorgänge, Browsernavigation und Filter-Vorschau. Die GPU- und Mikrofonänderungen benötigen zusätzlich Tests auf realer Hardware. Die Testergebnisse belegen keine vollständige Sicherheitsprüfung.

Technische Grundlagen finden sich in der [Android-Dokumentation zur LAN-Berechtigung](https://developer.android.com/privacy-and-security/local-network-permission), der [Camera2-Referenz](https://developer.android.com/reference/android/hardware/camera2/CameraCaptureSession) und den RFCs zu [HTTP/1.1](https://www.rfc-editor.org/rfc/rfc9112) und [WebSocket](https://www.rfc-editor.org/rfc/rfc6455).


### Browser-Ladeverhalten und Regressionstests

Die Website lädt lokale ES-Module und lädt auf Vorschauseiten das Filtermodul vor. Nach kurzem Verweilen mit Maus oder Tastaturfokus kann die Navigation eine HTML-Seite derselben Herkunft mit niedriger Priorität abrufen. Höchstens zwei Abrufe laufen gleichzeitig, insgesamt höchstens acht Seiten pro Besuch. Datensparmodus und langsame Verbindungen deaktivieren das Vorladen. Beim Verlassen werden laufende Abrufe abgebrochen. Ob die nächste Navigation die Antwort wiederverwendet, entscheidet der Browsercache.

Die LAN-Oberfläche lädt nur ihr lokales Skript vor. Kamera-, Audio- und Steuerendpunkte werden nie vorsorglich geöffnet. Ton startet erst nach Auswahl von „Hier mithören“. Die CSP erlaubt Skripte nur von der eigenen Herkunft. Inline-Stile bleiben für das mitgelieferte Stylesheet und dynamische Anzeigeeinstellungen erlaubt.

Für Browsertests `node tests/site-browser.mjs`, `node tests/site-demo.mjs` und `bash tests/browser.sh` ausführen. Chrome oder Chromium muss installiert sein. Die Website-Prüfung umfasst beide Sprachen, responsive Breiten und alle 22 Vorschaufilter. Die LAN-Prüfung verwendet synthetische Quellen über Loopback.

## Freigabe

Für jede neue VERSION einen datierten Abschnitt in [CHANGELOG.md](CHANGELOG.md) ergänzen. Der Workflow übernimmt ihn und ergänzt alle Commits seit dem vorherigen Release-Tag. Prüfung mit `python3 tools/release-notes.py --check`.

1. Java 17, Android-SDK-Plattform 37.2, Build Tools 37.0.0, AGP 9.4.1 und den mitgelieferten Gradle-Wrapper verwenden. Für die Einrichtung der Bauwerkzeuge kann Internet nötig sein. Bei gefülltem Cache ist Gradle mit `--offline` nutzbar.
2. Nur [VERSION](VERSION) ändern. Vier Zahlen zwischen 0 und 99 werden zur Basis 100 in den Versionscode umgerechnet. Prüfen, dass der Code steigt. Bauen und testen. Die Debug-Version auf einem Testgerät mit `adb install -r app/build/outputs/apk/debug/app-debug.apk` installieren.
3. `app/build/outputs/apk/release/app-release-unsigned.apk` prüfen. Das unsignierte Paket lässt sich nicht direkt installieren. Keine Signaturschlüssel einchecken. Der Workflow baut bei Änderungen an main und bei Pull Requests. Die Signatur für GitHub entsteht separat im Release-Job.
4. Im sauberen Release-Commit `python3 tools/fdroid.py > /tmp/org.zerodot1.zoomcraft.yml` ausführen. Entwurf, Commit-Hash, Lizenz, Kategorie und manuelle Aktualisierung prüfen. Beschreibungen und Screenshots liegen in fastlane/metadata/android. Vor einem Merge Request die SDK-Verfügbarkeit und das Baurezept in fdroiddata prüfen. Aufnahme und reproduzierbare Builds sind noch nicht bestätigt. [Offizielle Anleitung](https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/)

## Automatische GitHub-Releases

Wenn der Build nach einer Versionsänderung erfolgreich war, die Veröffentlichung aber vor dem Erstellen des Tags scheiterte, starte **Android Build & Release** auf main manuell mit **Publish the current version**. Bestehende Tags werden nicht überschrieben.

Ein Push auf main mit einer höheren Nummer in VERSION erzeugt nach erfolgreichen Prüfungen das Tag `v<VERSION>` am gebauten Commit und ein GitHub-Release. Vorher kein Tag von Hand anlegen. Ein Push mit unveränderter Version baut nur Testartefakte. Ein niedrigerer Wert bricht den Build ab. Mehrere Commits in einem Push ergeben höchstens ein Release für den letzten Stand. Mit `tests/release.sh` lässt sich die Erkennung lokal prüfen.

| Datei | Verwendung |
|---|---|
| `ZoomCraft-<Version>.apk` | Signierte GitHub-Ausgabe für Android 17 oder neuer |
| `ZoomCraft-<Version>-unsigned.apk` | Unsignierte Kopie zur Prüfung oder eigenen Signatur |
| `ZoomCraft.apk` | Identische signierte Kopie für den Direktdownload auf der Webseite |
| `SHA256SUMS.txt` | SHA-256-Prüfsummen aller APK-Dateien |
| `signature.txt` | Prüfprotokoll des Android-Werkzeugs apksigner |

Lade alle drei APK-Dateien und die Prüfsummen in dasselbe leere Verzeichnis. Prüfe mit `sha256sum -c SHA256SUMS.txt` und für die signierte Datei zusätzlich mit `apksigner verify --print-certs DATEI.apk`. Der SHA-256-Fingerabdruck des GitHub-Zertifikats ist `3ef2515babadc6c650e303e415d1760f906c67b0a4041b811b6153349fb3d4c1`. Die Prüfsumme einer APK ändert sich bei Updates, der Zertifikatsfingerabdruck bleibt gleich. F-Droid, Debug- und Eigenbauten können andere Signaturen haben. Eine Deinstallation löscht die Einstellungen.

Der manuelle Start von **Android Build & Release** auf main prüft die Signatur ohne Tag oder Veröffentlichung. Das Testartefakt bleibt drei Tage verfügbar. Bei Fehlern den Lauf untersuchen und nach Behebung vorübergehender Probleme denselben Lauf wiederholen. Bereits vergebene Tags nicht überschreiben.

Der PKCS12-Schlüssel mit Alias `zoomcraft` und das Passwort werden über die Actions-Secrets `ZOOMCRAFT_KEYSTORE_BASE64` und `ZOOMCRAFT_STORE_PASSWORD` bereitgestellt. Nur der Signaturschritt erhält die Werte. Der Runner entfernt die temporäre Schlüsseldatei. Änderungen an Workflows und Schreibrechten sorgfältig prüfen, da berechtigte Workflows Secrets verwenden können. Sichere Schlüssel und Passwort außerhalb des Repositorys verschlüsselt und getrennt. Bei Schlüsselverlust sind reguläre Updates mit derselben Signatur gefährdet.

## Projektseite

[de.html](docs/de.html) öffnen oder lokal mit `python3 -m http.server 8000 --bind 127.0.0.1 --directory docs` bereitstellen. Beide Sprachen gemeinsam pflegen. Bei CSS-Änderungen `npm --prefix tools/site ci --ignore-scripts` und dann `npm --prefix tools/site run build` ausführen. Die erzeugte docs/site.css einchecken. Tailwind ist ein Entwicklungswerkzeug mit [MIT-Lizenzhinweis](docs/Tailwind-LICENSE.txt). Die statische Seite lädt nur eigene Dateien und Systemschriften. Die gekennzeichneten externen Links sind beabsichtigt. Die LAN-Oberfläche liegt separat in app/src/main/assets.

Solange das Repository privat ist, überspringt der Workflow die Veröffentlichung. Nach der Freigabe unter **Settings → Pages → GitHub Actions** wählen und **Publish ZoomCraft website** auf main starten. Spätere Änderungen in docs auf main lösen die Veröffentlichung aus. Hochgeladen wird nur docs. Vorgesehene Adresse nach der Veröffentlichung ist [zerodot1.github.io/ZoomCraft](https://zerodot1.github.io/ZoomCraft/). Vorher Angaben zum Hosting und Kontakt prüfen. [GitHub-Pages-Dokumentation](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site)

## Praxis im Supermarkt

ZoomCraft wurde beim Lesen eines Preisschilds im Supermarkt praktisch eingesetzt. Die Aufnahme in docs/screens/supermarket.jpg dokumentiert 6,4-fache Vergrößerung. Die Bedienungshilfe kann über den Android-Kurzbefehl geöffnet werden. Weitere Geräte und Funktionen benötigen eigene Tests.

Die gemeinsame Navigation wird über `python3 tools/site/navigation.py` aktualisiert. Der Pages-Workflow prüft Navigation und lokale Links.

## Suchmaschinen und Veröffentlichung

Die Pages-Prüfung führt `python3 tests/check_seo.py` aus. Die Sitemap liegt unter https://zerodot1.github.io/ZoomCraft/sitemap.xml. Ich kann sie nach Verifizierung der Website in Google Search Console und Bing Webmaster Tools einreichen. Die robots.txt im Projektordner steuert keine Domain-weiten Crawling-Regeln. Die Datei llms.txt bietet eine optionale Übersicht für Sprachmodelle und garantiert keine Aufnahme oder Empfehlung.

Die Rauschminderung der Kamera verwendet standardmäßig einen unterstützten Modus mit geringer Latenz. Aus und hohe Qualität werden nur bei Unterstützung angefordert. Sonst wird ein verfügbarer schneller Modus oder die Kameravorlage verwendet. Hohe Qualität kann die Latenz erhöhen. Der Schärfefilter passt seine Stärke standardmäßig an die Helligkeit an. Schalte die Anpassung aus, um den eingestellten Reglerwert unverändert zu verwenden. Die Einstellungen sind auch in der LAN-Oberfläche verfügbar.
