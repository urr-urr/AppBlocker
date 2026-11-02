# AppBlocker

Digital-Wellbeing-App für Android, gebaut für **GrapheneOS**: Bildschirmzeit messen, Apps begrenzen, Fokus-Sitzungen, Schlafenszeit, Website- und Kurzvideo-Sperre. Funktional angelehnt an [Mindful](https://github.com/akaMrNagar/Mindful), aber eine eigenständige native Neuimplementierung in Kotlin und Jetpack Compose.

- Komplett offline, keine Konten, kein Tracking, keine Google-Dienste
- Keine Abhängigkeit von Google Play Services (läuft ohne Sandboxed Play)
- Englische Oberfläche mit Datum und Uhrzeit im deutschen Format (z. B. „Mon, 2.11.“, „20:00“), Material You (dynamische Farben) in reinem Schwarz (AMOLED) für OLED-Displays wie das des Pixel 9a

## Unterschiede zu Mindful

| Thema | Mindful | AppBlocker |
| --- | --- | --- |
| Ausgeschlossene Apps | Werden nur aus der Live-Nutzung von *heute* entfernt. Vortage, Wochendiagramm und Durchschnitt zählen sie weiter mit. | Ausschluss gilt überall und rückwirkend: heute, Verlauf, Wochendiagramm, Durchschnitt, Dashboard. Die eigene Nutzung der App bleibt auf ihrer Detailseite sichtbar. |
| Nutzung korrigieren | Nicht möglich | Für jede App und jeden gespeicherten Tag (auch heute) lässt sich die Bildschirmzeit korrigieren oder nachtragen. Der Messwert bleibt erhalten, die Korrektur kann jederzeit zurückgesetzt werden. |
| Messung | Fehlendes „Pausiert“-Ereignis lässt eine App bis Mitternacht weiterzählen | Bildschirm-aus, Neustart und App-Wechsel beenden offene Sitzungen. Sitzungen überlappen nie. |
| Benachrichtigungs-Bündelung | Ja | Bewusst weggelassen |
| Internet-Sperre per VPN | Ja | Weggelassen, damit ein eigenes VPN (z. B. Mullvad) aktiv bleiben kann |
| WLAN-/Mobildaten-Statistik | Ja | Weggelassen, es wird nur die Bildschirmzeit erfasst |

### Wie Korrekturen funktionieren

- **Stats** → Tag im Wochendiagramm antippen → App antippen → „Correct“. Oder auf der App-Seite einen Tag wählen und „Correct usage on …“.
- „Add usage for an app“ fügt Zeit für eine App hinzu, die an diesem Tag gar nicht erfasst wurde.
- Für vergangene Tage ist der eingegebene Wert absolut. Für **heute** wird Nutzung, die *nach* dem Speichern dazukommt, weiterhin addiert. Korrigierte Werte zählen auch für Tageslimits und Gruppenlimits.
- Abgeschlossene Tage werden in einer lokalen Datenbank gespeichert (das System hält Rohdaten nur ca. 7 bis 10 Tage vor). Dadurch bleiben Verlauf und Korrekturen dauerhaft erhalten.
- Im Unbesiegbar-Modus kann die heutige Nutzung von Apps mit Zeitlimit nur im Entsperr-Zeitfenster nach unten korrigiert werden.

## Von Mindful wechseln

Ein Update „über“ Mindful ist nicht möglich: Android installiert Updates nur mit gleichem Paketnamen und gleichem Signaturschlüssel, und den Schlüssel von Mindful hat nur dessen Entwickler. Stattdessen übernimmt AppBlocker die Daten aus Mindfuls Datenbank-Export:

1. In Mindful: Einstellungen → Datenbank → „Datenbank exportieren“.
2. AppBlocker installieren. Im Einrichtungsbildschirm (oder später unter „More → Backup“) „Import from Mindful“ antippen und die exportierte Datei wählen.
3. Danach in Mindful die Bedienungshilfe ausschalten oder Mindful deinstallieren, sonst sperren beide Apps gleichzeitig.

Übernommen werden: App-Limits (Zeit, Starts, erlaubte Zeit), Gruppen, ausgeschlossene Apps, Schlafenszeit, gesperrte Fokus-Apps und „Nicht stören“, Fokus-Verlauf, Website-Sperrliste, Erotik-Filter, Shorts/Reels-Sperren mit Kontingent, Unbesiegbar-Modus samt Zeitfenster, App-Sperre und der Nutzungsverlauf (nur Tage, die AppBlocker nicht selbst gemessen hat). Nicht übernommen werden die Internet-Sperre, Benachrichtigungs-Einstellungen sowie Instagram Explore, Snapchat Discover und Facebook Reels.

## Funktionen

- **Today**: Bildschirmzeit, Durchschnitt der letzten 14 Tage, Wochenverlauf, Fortschritt aller Limits, meistgenutzte Apps
- **Stats**: Wochenansicht der Bildschirmzeit, Tagesliste pro App, Korrekturen, ausgeschlossene Apps separat
- **App-Seite**: Wochenverlauf der App, ihr Durchschnitt der letzten 14 Tage, Korrekturen, Limits
- **Limits pro App**: Tageslimit, maximale Starts pro Tag, erlaubtes Zeitfenster (auch über Mitternacht)
- **Gruppen**: gemeinsames Tageslimit und Zeitfenster für mehrere Apps
- **Focus**: Timer oder Stoppuhr, Sitzungsarten, gesperrte Apps, optional „Nicht stören“, strikte Sitzungen, Verlauf und Statistik, Schnelleinstellungs-Kachel
- **Schlafenszeit**: Zeitplan nach Wochentagen, gesperrte Apps, optional „Nicht stören“
- **Websites & Kurzvideos**: eigene Sperrliste, Erotik-Filter, YouTube Shorts, Instagram Reels, Snapchat Spotlight, Reddit-Videofeed (sofort sperren oder Tageskontingent)
- **Notfallpause**: alle Sperren für einige Minuten aufheben, begrenzte Anzahl pro Tag
- **Unbesiegbar-Modus**: verschärfen geht immer, lockern nur in einem täglichen Zeitfenster
- **Schutz**: App-Sperre per Fingerabdruck/PIN, Deinstallationsschutz (Geräteadministrator), Manipulationsschutz gegen „Beenden erzwingen“ und das Abschalten der Bedienungshilfe (siehe unten)
- **Nutzungs-Banner**: kleine Anzeige oben mit der heutigen Nutzung (z. B. „20 min“) bei jedem 10-Minuten-Schritt einer App mit Zeitlimit (Intervall einstellbar), dazu „5 min left“ und „1 min left“, bevor ein Limit greift. Wird über die Bedienungshilfe eingeblendet, ohne zusätzliche Berechtigung.
- **Sicherung**: Import aus Mindful, Export/Import als JSON (Einstellungen, Limits, Gruppen, Verlauf, Korrekturen, Fokus-Sitzungen)
- **Darstellung**: standardmäßig immer dunkel mit reinem Schwarz (Hintergrund und Flächen #000000, Karten eine Tonstufe dunkler als üblich, Farben vom Hintergrundbild). Unter „More → Appearance“ kann die App stattdessen dem hellen/dunklen Systemdesign folgen.

### Manipulationsschutz

„Beenden erzwingen“ ist der wirksamste Weg, AppBlocker auszuhebeln: Android schaltet die Bedienungshilfe einer zwangsbeendeten App dauerhaft ab, und die App startet erst wieder, wenn man sie von Hand öffnet. Bis dahin sperrt nichts mehr. Dieselbe Wirkung haben das direkte Abschalten der Bedienungshilfe, der Entzug des Nutzungsdatenzugriffs (keine Zeitlimits mehr) und „Speicher löschen“ (alle Einstellungen weg).

Der Manipulationsschutz (More → Invincible mode & protection, standardmäßig an) schließt deshalb im Unbesiegbar-Modus außerhalb des Entsperr-Zeitfensters und während strikter Fokus-Sitzungen sofort diese Seiten von AppBlocker in den Systemeinstellungen:

- App-Info und Akku-Details (dort sind „Beenden erzwingen“, „Speicher löschen“ und „Archivieren“)
- die Bedienungshilfe-Seite („AppBlocker verwenden“)
- die Seite „Nutzungsdatenzugriff“, solange der Zugriff erteilt ist
- mit Deinstallationsschutz die Seite zum Deaktivieren des Geräteadministrators

Die Seiten werden über ihre Texte in der Systemsprache erkannt, die AppBlocker direkt aus der Einstellungen-App liest. App-Infos anderer Apps und die Übersichtslisten bleiben bedienbar. Zusätzlich graut Android „Beenden erzwingen“ und „Speicher löschen“ für aktive Geräteadministratoren selbst aus, der Deinstallationsschutz verstärkt den Manipulationsschutz also.

Grenzen: Gegen ADB (`adb shell am force-stop`, `pm clear`) und den abgesicherten Modus kann eine App sich nicht wehren.

## Installation auf GrapheneOS

1. APK installieren (z. B. aus dem GitHub-Actions-Artefakt oder selbst gebaut).
2. App öffnen, im Einrichtungsbildschirm die Berechtigungen erteilen:
   - **Nutzungsdatenzugriff** (erforderlich): misst die Bildschirmzeit.
   - **Bedienungshilfe** (erforderlich zum Sperren): Einstellungen → Bedienungshilfen → AppBlocker.
     Ist der Schalter ausgegraut, wurde die APK „von außen“ installiert: App-Info von AppBlocker → ⋮ (oben rechts) → „Eingeschränkte Einstellungen zulassen“, danach erneut versuchen.
   - Optional: Benachrichtigungen (Fokus-Timer), „Nicht stören“-Zugriff, exakte Alarme, Akku-Optimierung ausnehmen.
3. AppBlocker fordert keine Internet-Berechtigung an.

Hinweise:

- Eine **Internet-Sperre** gibt es bewusst nicht (sie bräuchte den VPN-Platz, der für Mullvad & Co. frei bleiben soll). Unter GrapheneOS kann man einer App stattdessen die Netzwerk-Berechtigung entziehen.
- **Launcher** werden beim ersten Start automatisch von der Gesamtzeit ausgeschlossen (lässt sich unter „More → Excluded apps“ rückgängig machen).
- Systemrelevante Apps (Launcher, Telefon, Einstellungen, System-UI, AppBlocker selbst) können nicht gesperrt werden, damit man sich nicht aussperrt.

## Bauen

Voraussetzungen: JDK 17 oder neuer, Android SDK (Plattform 36).

```bash
./gradlew testDebugUnitTest assembleRelease
```

Die APK liegt danach unter `app/build/outputs/apk/release/app-release.apk`.

### Signieren

Alle Builds (lokal, GitHub Actions, jede Sitzung) werden mit dem Schlüssel in `signing/appblocker.keystore` signiert. Dadurch lässt sich jede neue Version direkt über die installierte App installieren, ohne Deinstallieren und ohne Datenverlust. Der Schlüssel liegt bewusst im (privaten) Repository: Wer Zugriff auf das Repository hat, könnte ebenfalls Updates signieren. Das Repository sollte daher privat bleiben.

Optional kann ein anderer Schlüssel verwendet werden, über `keystore.properties` im Projektordner (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) oder die GitHub-Secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Ein Schlüsselwechsel erfordert einmal Deinstallieren: vorher unter „More → Backup“ exportieren und danach importieren.

## Aufbau

```
app/src/main/java/io/github/urrurr/appblocker/
  usage/      Nutzungsmessung (UsageCalculator), Verlauf, Korrekturen, Ausschlüsse
  enforce/    Bedienungshilfe-Dienst, Entscheidungslogik, Sperrbildschirm, Website/Kurzvideo-Erkennung, Unbesiegbar-Modus
  data/       Room-Datenbank, Einstellungen, Limits, Fokus
  system/     Alarme, „Nicht stören“, Benachrichtigungen, Kachel, Berechtigungen
  backup/     JSON-Sicherung und Import aus Mindful
  ui/         Compose-Oberfläche
```

Die Kernlogik (Messung, Korrekturen, Ausschlüsse, Limits, Unbesiegbar-Modus, Mindful-Import) ist mit Unit-Tests abgedeckt: `./gradlew testDebugUnitTest`.
