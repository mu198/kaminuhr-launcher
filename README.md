# Kaminuhr Launcher

Ein ruhiger Startbildschirm (Launcher) für Android-Tablets in Senioreneinrichtungen, auf Basis der [Kaminuhr](https://github.com/mu198/kaminuhr).

- Die Kamin- und Jahreszeiten-Szene der Kaminuhr füllt den ganzen Bildschirm: Uhrzeit, Tageszeit, Datum, echtes Wetter, Countdown zum nächsten Feiertag, „Jetzt läuft“
- Davor schwebt unten eine Leiste mit bis zu fünf Apps in normaler Größe, wie bei einem gewöhnlichen Tablet, dazu „Mehr“
- Radio-Steuerung auf dem Startbildschirm: zuletzt gehörter Sender, Einschalten, Senderwahl; läuft das Radio, Lauter, Leiser, Pause und Senderwechsel
- „Mehr“ führt zu Seite 2 und bei Bedarf Seite 3 mit je bis zu zwölf weiteren Apps (Mediatheken, Spiele, LibreTube …). Nach fünf Minuten ohne Berührung geht es von selbst zurück zum Kamin.
- Neu installierte Apps erscheinen von selbst auf Seite 2, gelöschte verschwinden (abschaltbar)
- Unten rechts „Personal“: mit der PIN des Tablets (Bildschirmsperre) zu den Einstellungen. Hat das Tablet keine Bildschirmsperre, gilt eine eigene PIN (anfangs **1234**, bitte gleich ändern). Dort legt das Personal fest, welche App auf Seite 1, auf Seite 2 oder gar nicht erscheint, vergibt Namen, ändert die Reihenfolge, wählt den Ort fürs Wetter, sucht nach Updates und erreicht alle Apps und die Android-Einstellungen.
- Ruhig: keine Töne, kein Blinken, Fenster blenden sanft ein

Die Kaminuhr selbst (normale App, Bildschirmschoner, Live-Hintergrund) bleibt eine eigene App. Kaminuhr, Kaminuhr Heim und Kaminuhr Launcher lassen sich nebeneinander installieren.

## Einrichten

1. APK aus den [Releases](../../releases) installieren.
2. Home-Taste drücken und „Kaminuhr Launcher“ als Standard wählen (oder Einstellungen › Apps › Standard-Apps › Startbildschirm).
3. Unten rechts „Personal“ antippen und die PIN des Tablets eingeben. Ohne Bildschirmsperre gilt die eigene PIN 1234, bitte gleich ändern.

Mindestens Android 7.1 (API 25).

## Berechtigungen

- **Internet**: Wetter, Ortssuche, Radio-Streams und Update-Suche auf GitHub
- **Installierte Apps sehen**: für die Kacheln
- **Apps installieren**: nur für die eigenen Updates aus den GitHub-Releases
- **Vordergrunddienst / Wakelock**: damit das Radio weiterspielt, wenn eine andere App offen ist
- **Zugriff auf Benachrichtigungen** (optional): nur um zu zeigen, welche Musik gerade läuft

## Selbst bauen

```sh
export ANDROID_SDK=~/Android/Sdk     # build-tools 36.0.0, platforms;android-36, cmdline-tools
./build.sh                           # -> out/kaminuhr-launcher-<version>.apk
```

Die Szene steckt in [`assets/schoner.html`](assets/schoner.html) und wird mit `?start=1` im Startbildschirm-Modus geladen. Der Startbildschirm selbst ist [`Start.java`](src/de/mu1989/kaminuhr/Start.java).

## Lizenz

[MIT](LICENSE)
