# NanoLink – Abnahme am 9. Dezember 2026

## Prüfumgebung und Build

| Prüfung | Soll | Ist | Umgebung |
|---|---|---|---|
| `./gradlew :app:assembleDebug` | Installierbares Debug-APK | Bestanden. APK unter `app/build/outputs/apk/debug/app-debug.apk`. | Linux x86_64, OpenJDK 25.0.4.1, Gradle 9.6.0, AGP 9.5.3, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 36`. |
| `./gradlew :app:lintDebug` | Keine Lint-Fehler | Bestanden. 0 Fehler, 21 Warnungen zu Abhängigkeitsständen, Ressourcen und Theme aus der Vorlage sowie UI-Texten. | Gleicher Build; Bericht unter `app/build/reports/lint-results-debug.html`. |
| `./gradlew :app:testDebugUnitTest` | Planer, Zustellung und Canvas-HTTP prüfen | Bestanden. 38 Tests, darunter 6 Planer-, 19 Zustell- und 12 Canvas-Tests. | JVM, feste Uhren, Canvas-Doppel und lokaler HTTP-Simulator. |
| `./gradlew :app:connectedDebugAndroidTest` | Plattformzustellung, Keystore, DataStore und Compose prüfen | Bestanden. 11 Tests, darunter 6 Compose-Tests, der Android-Zustelltest und 3 DataStore-Tests. Keine übersprungenen Tests. | Android-Emulator `Medium_Phone_API_36.0`, `sdk_gphone64_x86_64`, Android 16, Build `BP22.250325.006`. Exakte Alarme für den Zustelltest erteilt. |
| Geräte- und Compose-Tests auf API 37 | Oberfläche und Laufzeitberechtigung auf Android 17 prüfen | **Ungetestet**. Das Projekt wurde gegen API 37 kompiliert. | API-37-SDK installiert. Kein entsprechender Emulator und kein Gerät verfügbar. |

## Planer, Zustellung und Oberfläche

| Fall | Soll | Ist | Umgebung |
|---|---|---|---|
| 07:00-Wecker, 30 Minuten Vorlauf | Start 06:30; einmaliger Fade bis 07:00 | Planer gibt 06:30 und 30 Minuten aus. Zustelltest zählt einen Fade einschließlich Doppelzustellung. | JVM mit fester Uhr und Canvas-Doppel. |
| Wecker vor dem Start auf 07:30 verschoben | Kein Befehl für 06:30; Neuplanung für 07:00 | Alte Zustellung verworfen, Start auf 07:00 gesetzt. | JVM mit steuerbarer Uhr und Canvas-Doppel. |
| Verschobener Wecker bis zum Canvas-HTTP-Befehl | Die alte 06:30-Zustellung bleibt ohne HTTP-Verkehr. Die auf 07:00 geplante und erst um 07:05 zugestellte Auslösung sendet einen 25-Minuten-Fade. Wiederholungen bleiben ohne weitere Befehle. | Vier `PUT`-Anfragen für die neue Zustellung. Sie setzen 1 % Helligkeit und 2700 K, schalten ein und setzen 60 % mit `duration: 1500`. Der Ausgang ist `SUCCEEDED`. | JVM mit echtem `AlarmSync`, `SunrisePlanner` und `NanoleafCanvasController` am lokalen HTTP-Simulator. |
| Echter Android-Einstiegspunkt nach Weckeränderung | Ein synthetischer Wecker wird erkannt, der exakte PendingIntent erreicht den Receiver und der Ausgang steht in DataStore. | Bestanden. Die ungekoppelte Testinstallation speichert `NO_CONTROLLER` für die gemeldete Weckzeit. | API-36-Emulator mit leerer Weckerliste und exaktem Alarmzugriff. |
| Einziger Wecker gelöscht oder Sync ausgeschaltet | Ausstehenden Start entfernen; eingereihte Zustellung abweisen | Kein Lichtbefehl. Bei Ausschalten endet auch der periodische Abgleich. | JVM mit Scheduler- und Canvas-Doppel. |
| Aktivierung um 06:50 für 07:00 | Sofort planen, beim Zustellen Restdauer berechnen | 06:50 und zehn Minuten im Planer. Zustelltest rechnet mit der Zustelluhr neu. Wiederholte Zustellungen lösen keinen weiteren Befehl aus. | JVM mit fester bzw. steuerbarer Uhr und Canvas-Doppel. |
| Morgenfilter und Android-Weckerfolge | 04:10 ergibt 03:40. Ein gemeldeter 03:00-Wecker ist ausgefiltert. Wenn Android später 07:00 meldet, wird der Start angezeigt. | Fenstergrenzen und 03:40 im Planertest bestätigt. Der Compose-Test wechselt vom ausgefilterten zum planbaren Wecker. | JVM und Compose-Test mit simulierten Zuständen auf API 36. |
| Zustellung an oder nach der Weckzeit | Der Start verfällt | Planer und Zustellung verwerfen den Weckzeitpunkt einschließlich der exakten Grenze. | JVM mit fester bzw. steuerbarer Uhr. |
| Prozess beendet, alter oder früherer Wecker | Alte Zustellung abweisen. Ausmaß einer verspäteten Erkennung praktisch erfassen. | Persistierte Zustände und überholte Revisionen in Tests geprüft. Android-Erkennungsverzögerung bei realer Weckeränderung und beendetem Prozess **ungetestet**. | JVM mit nachgebildetem Prozessneustart; Samsung-Telefon nicht verfügbar. |
| Neustart, erstes Entsperren, Zonen- oder Zeitwechsel, Zugriffsentzug | Neuplanen; bei wiederholter Ortszeit die jeweiligen Instants verwenden; fehlenden Zugriff anzeigen | Zeitrücksprung, Zonenfilter, zwei Instants für 02:10 beim Winterzeitwechsel sowie Zugriffswechsel simuliert. Compose bietet die Aktion für fehlenden Alarmzugriff an. Physischer Neustart, erstes Entsperren und Systementzug **ungetestet**. | JVM und Compose-Test auf API 36; kein physisches Samsung-Telefon. |
| Unterbrochener Zustellversuch | Die Oberfläche zeigt einen aktiven Versuch als laufend. Nach Abbruch oder Neustart ohne bestätigtes Ergebnis zeigt sie einen unklaren Ausgang. Derselbe Weckzeitpunkt löst keinen zweiten Fade aus. | Bestanden. DataStore liest einen offenen Versuch mit der aktuellen Prozesskennung weiterhin als laufend und mit einer alten oder fehlenden Kennung als unklar. Der Zustelltest bricht den laufenden Versuch im selben Prozess ab und zählt nach erneuter Zustellung weiterhin genau einen Fade-Aufruf. Compose zeigt unterschiedliche Meldungen für laufende und unterbrochene Versuche. | JVM mit steuerbarer Uhr und Canvas-Doppel; DataStore mit nachgebildetem Prozesswechsel und Compose auf API 36. |
| Prozessneustart nach abgeschlossener Zustellung | Revision und Ergebnis bleiben erhalten. Derselbe Weckzeitpunkt löst keinen zweiten Fade aus. | Bestanden. Abgeschlossene Zustellung und verschlüsselte Kopplung überdauern das Wiederöffnen des Speichers. | JVM und DataStore-/Keystore-Instrumentierung auf API 36. |
| WLAN getrennt, IP gewechselt, Token abgewiesen | Ursache und Wiederherstellung sichtbar; neue IP verifizieren; kein Start nach der Weckzeit | Simulierte HTTP-Fehler stoppen die Befehlsfolge. An eine andere IP wird das alte Token nicht gesendet. Die Compose-Tests prüfen die Aktionen für erneute Suche und Kopplung. | JVM-HTTP-Simulator und Compose-Test auf API 36. Physischer LAN-Wechsel **ungetestet**. |
| Kopplung, Bildschirmvorschau und Lichttest | Manuelle IP führt zur Kopplung; Vorschau und expliziter Lichttest lösen getrennte Aktionen aus | HTTP-Simulator bestätigt Kopplung mit Identitätsabfrage sowie 20 % Helligkeit und 2700 K vor dem Einschalten. Compose prüft die Trennung der Aktionen. | JVM-HTTP-Simulator und Compose-Test auf API 36. |

## Physische Prüfungen

Für die folgenden Fälle waren kein Samsung-Telefon und kein Canvas verfügbar. Telefonmodell, physische Android-Version, Samsung-Clock-Version, Canvas-Firmware und gegebenenfalls Nanoleaf-App-Version sind daher noch zu erfassen.

| Fall | Soll | Ist |
|---|---|---|
| Gesperrtes Telefon, 07:00-Wecker, 30 Minuten Vorlauf | Lichtstart 06:30, gemessene Starthelligkeit und Zielzeit, Samsung Clock klingelt um 07:00 | **Ungetestet** |
| Samsung Clock im Vorder- und Hintergrund | 07:00 anlegen, auf 07:30 verschieben, früheren Wecker hinzufügen, beide einzeln deaktivieren. Nach gewöhnlichem Prozessende wiederholen und Erkennungslatenz messen. | **Ungetestet** |
| Wecker verschieben, löschen oder Sync deaktivieren | Keine veraltete Zustellung. Nach Verschieben auf 07:30 beginnt der neue Fade um 07:00. | **Ungetestet** |
| Erstes Entsperren, Zeit- und Zonenwechsel, exakten Zugriff entziehen | Aus aktuellem Zustand planen. Fehlt der Zugriff, zeigt die App die passende Aktion. | **Ungetestet** |
| Koppeln, Discovery, Adresswechsel und Tokenwiderruf | IP und NSD identifizieren Canvas. Neue IP mit frischem Token und Seriennummer prüfen. Erreichbarkeit und Ablehnung sichtbar. | **Ungetestet** |
| Ausgeschalteter Canvas nach zuletzt hoher Helligkeit | Gedimmter Start ohne Aufblitzen; Starthelligkeit messen. | **Ungetestet** |
| Kurzer Fade, 30 Minuten und 60 Minuten | Start-, Zwischen- und Zielhelligkeit und Zielzeit messen. Nach dem Befehl das Telefon trennen und die Fortsetzung prüfen. | **Ungetestet**. Hardwaregrenze und Kurve sind offen. |
| Benannter Nanoleaf-App-Zeitplan | Ausführung bei ausgeschaltetem Telefon und im LAN ohne Internet bei isolierten Automationszentralen prüfen. Testzeitplan anschließend entfernen. | **Ungetestet**. |
| Öffentliches API-Vorkommnis auf Canvas | Einen eindeutig identifizierbaren Eintrag erstellen, ersetzen und löschen können. | Dokumentationsprüfung durchgeführt. Die veröffentlichte REST-API führt keine Endpunkte für diese Aktionen auf. Firmwareverhalten **ungetestet**. |

Version 1 plant den Start unter Android. Die dokumentierte Canvas-API unterstützt Helligkeitsdauer in Sekunden. Zeitpläne der Nanoleaf-App und die verlässlich unterstützten Fade-Dauern sind Gegenstand der physischen Prüfung. [Canvas OpenAPI](https://nanoleaf.atlassian.net/wiki/spaces/nlapid/pages/2789310530/Nanoleaf+Light+Panels+Open+API+Documentation) · [Nanoleaf-App-Zeitpläne](https://support.nanoleaf.me/hc/en-us/articles/36323864944532-In-the-App-Feature-Create-Automate-Schedules)

Die Einrichtung und die Schritte für den ersten Morgen stehen in [EINRICHTUNG.md](EINRICHTUNG.md).
