# Kaminuhr Launcher

Ein ruhiger Startbildschirm (Launcher) für Android-Tablets in Senioreneinrichtungen, auf Basis der [Kaminuhr](https://github.com/mu198/kaminuhr).

- Die Kamin- und Jahreszeiten-Szene der Kaminuhr füllt den ganzen Bildschirm: Uhrzeit, Tageszeit, Datum, echtes Wetter (im Fenster nur das, was draußen wirklich ist, und passend zur Tageszeit: Morgendämmerung, Sonne, Abendrot, nachts Mond, nach echtem Sonnenauf- und -untergang am Wetter-Ort), Countdown zum nächsten Feiertag, „Jetzt läuft“
- Am rechten Rand steht hochkant eine Leiste mit bis zu sechs Apps in normaler Größe, darunter „Mehr“
- Unten links, bis an den Kamin, die Radio-Steuerung: zuletzt gehörter Sender, Einschalten, Senderwahl; läuft das Radio, Lauter, Leiser, Pause und Senderwechsel. Sender: Antenne Brandenburg, rbb 88.8, Radio Paradiso, Fritz, RADIO BOB!, Schlager Radio, Radio Paloma, Paloma Kultschlager, MDR Schlagerwelt, in der Weihnachtszeit zusätzlich Weihnachtsschlager und Weihnachts-Hits. Spielt eine andere App Musik (z. B. Spotify), zeigt die Karte stattdessen Titel und Cover.
- „Mehr“ führt zu Seite 2 und bei Bedarf Seite 3. Sie fassen so viele Apps, wie auf den Bildschirm passen (12 bis 36). Nach fünf Minuten ohne Berührung geht es von selbst zurück zum Kamin.
- Neu installierte Apps erscheinen von selbst auf Seite 2, gelöschte verschwinden (abschaltbar)
- Tiere und kleine Geschichten: Alle paar Minuten kommt ganz ruhig ein Tier vorbei, und unter der Uhr stehen ein paar Sätze wie aus einem Bilderbuch. Egon, der Mops, schnarcht am Kamin, Kater Carlo kuschelt sich an ihn, Minka spielt mit dem Wollknäuel oder jagt Pieps bis ins Mauseloch, Bello und Waldi, der Dackel, schauen vorbei, hinter dem Baum lugt jemand hervor, dazu Rotkehlchen, Igel und Osterhase je nach Jahreszeit. Nachts schläft höchstens jemand am Kamin.
- Kleine Überraschungen: Tiere antippen, den Baum antippen, aufs Mauseloch tippen, dreimal schnell auf die Uhrzeit tippen; an Weihnachten tragen die Tiere Mützen, an Silvester Partyhüte
- „Personal“ oben rechts und unten auf Seite 2/3: mit der PIN des Tablets (Bildschirmsperre) zu den Einstellungen. Hat das Tablet keine Bildschirmsperre, gilt eine eigene PIN (anfangs **1234**, bitte gleich ändern). Dort legt das Personal fest, welche App in der Leiste, auf Seite 2 oder gar nicht erscheint, vergibt Namen, ändert die Reihenfolge per Ziehen am Griff ≡ (die Liste steht geordnet nach Leiste, Seite 2 und Seite 3, ausgeblendete Apps unten nach dem Alphabet), wählt den Ort fürs Wetter, sucht nach Updates und erreicht alle Apps und die Android-Einstellungen.
- Nach 1 Minute ohne Berührung blenden App-Leiste und Radio-Steuerung sanft aus, damit Kamin und Tiere frei stehen. Uhr und Schrift bleiben, das Radio spielt weiter. Die erste Berührung holt die Leisten nur zurück und startet nichts (unter „Personal“ abschaltbar).
- Extras unter „Personal“, jedes einzeln schaltbar und anfangs aus:
  - **Fotoschau**: Wenn niemand den Bildschirm benutzt, laufen Familienfotos aus einem Nextcloud-Freigabelink (wird alle 6 Stunden aufgefrischt)
  - **Tagesplan**: unter der Uhr der nächste Termin, z. B. „Ab 15:30 Uhr: Vesper“. Eine Zeile je Termin, auch mit Wochentagen („Mo-Fr 10:00 Beschäftigungsrunde“). „ab“ und „gegen“ aus dem Plan bleiben in der Anzeige stehen.
  - **Speiseplan**: für heute und die nächsten 13 Tage je ein oder zwei Gerichte eintragen. Unter der Uhr steht bis 14 Uhr das Essen des Tages, z. B. „Menü 1: Kohlrabieintopf“ und „Menü 2: Nudeln mit Tomatensoße“.
  - **Nachtmodus**: abends gedimmt und höchstens 30 % Lautstärke (Zeiten und Lautstärke einstellbar)
- Läuft auf dem 32-Zoll-Bildschirm, dem Tablet und auch auf dem Handy, hochkant wie quer. Auf schmalen Bildschirmen stehen die Knöpfe auf Seite 2 untereinander, jede App in den Einstellungen ist zweizeilig, und das Radio zeigt im Hochformat oben den Sender und darunter die Knöpfe.
- Ruhig: keine Töne, kein Blinken, nichts springt auf, alles blendet sanft ein

Die Kaminuhr selbst (normale App, Bildschirmschoner, Live-Hintergrund) bleibt eine eigene App. Kaminuhr, Kaminuhr Heim und Kaminuhr Launcher lassen sich nebeneinander installieren.

## Einrichten

1. APK aus den [Releases](../../releases) installieren.
2. Home-Taste drücken und „Kaminuhr Launcher“ als Standard wählen (oder Einstellungen › Apps › Standard-Apps › Startbildschirm).
3. Oben rechts „Personal“ antippen und die PIN des Tablets eingeben. Ohne Bildschirmsperre gilt die eigene PIN 1234, bitte gleich ändern.

Mindestens Android 7.1 (API 25).

## Berechtigungen

- **Internet**: Wetter, Ortssuche, Radio-Streams, Fotoschau (nur wenn eingeschaltet) und Update-Suche auf GitHub
- **Installierte Apps sehen**: für die Kacheln
- **Apps installieren**: nur für die eigenen Updates aus den GitHub-Releases
- **Vordergrunddienst / Wakelock**: damit das Radio weiterspielt, wenn eine andere App offen ist
- **Zugriff auf Benachrichtigungen** (optional): nur um zu zeigen, welche Musik gerade läuft

## Selbst bauen

```sh
export ANDROID_SDK=~/Android/Sdk     # build-tools 36.0.0, platforms;android-36, cmdline-tools
./build.sh                           # -> out/kaminuhr-launcher-<version>.apk
```

Die Szene steckt in [`assets/schoner.html`](assets/schoner.html) und wird mit `?start=1` im Startbildschirm-Modus geladen. Im Browser lassen sich die Tiere mit `?tier=mops`, `carlo`, `kuscheln`, `jagd`, `baum`, `dackel`, `katze`, `hund`, `wolle`, `maus`, `vogel`, `igel` oder `hase` sofort ausprobieren. Der Startbildschirm selbst ist [`Start.java`](src/de/mu1989/kaminuhr/Start.java).

## Lizenz

[MIT](LICENSE)
