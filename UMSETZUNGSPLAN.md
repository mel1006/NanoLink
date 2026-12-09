# NanoLink mit vier Agents umsetzen

**Ziel für Version 1** ist ein lokal gesteuertes Aufwachlicht. Bei einem Wecker um 07:00 und 30 Minuten Vorlauf startet Canvas um 06:30 gedimmt und erreicht um 07:00 die gewählte Helligkeit. Samsung Clock klingelt wie gewohnt. Android liefert jeweils den nächsten gemeldeten Wecker. Dieser kann auch von einer anderen App stammen.

**Ausgangspunkt** ist ein einzelnes Android-Modul mit Compose, Material 3, einer Beispiel-Activity und Beispieltests. Für alle vier Agents gelten die SDK-Werte des App-Moduls (`minSdk = 36`, `targetSdk = 37`, `compileSdk = 37`). Die App unterstützt Geräte ab API 36 und steuert einen Canvas-Controller im lokalen WLAN. [Gradle-Konfiguration](app/build.gradle.kts) Die Vorlage im Projektstamm und ihre Kopie unter `app/` sind identisch. [Originalplan](nanoleaf-alarm-codex-plan.md)

## Reihenfolge und Übergaben

| Etappe | Wer arbeitet woran? | Übergabe |
|---|---|---|
| 1 · Schnittstellen | A legt die gemeinsamen Kotlin-Typen und Schnittstellen an und prüft den Debug-Build mit der SDK-Konfiguration des Projekts. B und C bereiten parallel ihre Geräteversuche vor. D entwirft die Ansichten für deren Ergebnisse. | Sobald die Schnittstellen kompilieren, können alle vier Agents unabhängig implementieren. |
| 2 · Parallele Umsetzung | A baut Planer und Speicher, B die lokale Canvas-Steuerung, C die Android-Weckeranbindung, D die Compose-Oberfläche. Jeder Agent testet seinen Bereich mit austauschbaren Gegenstellen. | C liefert zuerst den nächsten Android-Wecker, B zuerst die manuelle Kopplung samt Lichttest. D stellt dafür früh eine bedienbare Ansicht bereit. |
| 3 · Integration | A verbindet zunächst Weckeranzeige und manuellen Lichttest in der App. Danach verbindet A Planer, Scheduler und Canvas. C prüft die Zustellung über den echten Android-Einstiegspunkt. D prüft den gesamten Ablauf vom Koppeln bis zum Aktivieren. | Der Weg von einer Weckeränderung bis zum Lichtbefehl funktioniert mit simuliertem Controller. Mit verfügbarem Samsung-Gerät und Canvas folgen die Messungen. |
| 4 · Abnahme | B protokolliert Canvas-Messungen, C Android-Beobachtungen, D prüft sichtbare Zustände und Einrichtung. A führt die Ergebnisse und Build-Prüfungen zusammen. | Einrichtungsanleitung, reproduzierbare Prüfergebnisse und Status jeder Geräteprüfung liegen vor. |

## Aufträge und Schreibbereiche

Alle Kotlin-Pfade beziehen sich auf `app/src/main/java/com/example/nanolink/`. Tests folgen derselben Paketaufteilung unter `src/test` und `src/androidTest` im App-Modul. A pflegt die gemeinsam genutzten Build-Dateien und das Manifest. B und C liefern dafür benötigte Abhängigkeiten, Berechtigungen und Receiver-Deklarationen an A.

### Agent A · Schnittstellen, Planung und Integration

- **Eigene Dateien:** `domain/`, `data/`, `MainActivity.kt`, App-Verdrahtung, Gradle-Dateien, Versionskatalog, Manifest und Backup-Regeln.
- **Erste Übergabe an B, C und D:** Gemeinsame Typen für Weckzeitpunkt (`Instant?`), Einstellungen mit Revision, Controller-Identität, geplanten Start und letztes Ergebnis festlegen. Der Planer erhält Weckzeit, aktuelle Zeit, lokale Zone und Einstellungen. C liefert die Weckzeit und stößt den Abgleich an. B bietet Kopplung, Identifikation, Lichttest und Fade mit expliziter Restdauer an. D beobachtet den App-Zustand und löst Benutzeraktionen aus. Der Speicher hält Einstellungen, Kopplung und Zustellstatus über Prozessneustarts hinweg.
- **Umsetzung:** Abhängigkeiten wählen, die mit dem Mindest-SDK des App-Moduls kompatibel sind. Einstellungen und Zustellzustand in DataStore speichern. Für das von B gelieferte Token Verschlüsselung mit einem Schlüssel aus Android Keystore bereitstellen. Revision, Vorkommnis und Zustellstatus konsistent speichern. Ein Zustellversuch lässt sich nach einem Neustart von einem neuen Vorkommnis unterscheiden.
- **Abnahme:** Reine Kotlin-Tests mit fester Uhr prüfen den 06:30-Start, einen verspäteten Einstieg, die Grenze am Weckzeitpunkt, das optionale Morgenfenster und eine doppelte Ortszeit beim Wechsel zur Winterzeit. Das Fenster gilt für die lokale **Weckzeit**, der Vorlauf wird vom tatsächlichen Zeitpunkt abgezogen.

### Agent B · Canvas koppeln und dimmen

- **Eigene Dateien:** `canvas/` und zugehörige Tests. Verwendet die Speicher- und Controller-Schnittstellen aus Etappe 1.
- **Erste Lieferung:** Manuelle IP-Eingabe aus D entgegennehmen. Im Kopplungsfenster über Port 16021 und `POST /api/v1/new` koppeln, Identität, Modell und Firmware lesen und einen ausdrücklich ausgelösten Lichttest über `PUT /api/v1/{token}/state` ermöglichen.
- **Danach:** NSD-Erkennung für `_nanoleafapi._tcp` ergänzen. Mit A und D den LAN-Zugriff für Ziel-SDK 37 umsetzen und dabei die API-Version des Geräts berücksichtigen. Unverschlüsseltes HTTP auf den ausgewählten lokalen Controller begrenzen, authentifizierte Redirects deaktivieren und Token aus Logs entfernen. Bei Adresswechsel die Identität vor Wiederverwendung des Tokens bestätigen. Stromzustand und Starthelligkeit mit begrenzten Zeitlimits setzen, anschließend den Fade für die übergebene Restdauer auslösen.
- **Abnahme:** Ein simulierter Controller prüft Befehlsfolge, Dauer, Timeout und abgewiesenes Token. Am Canvas mit ausgeschalteten Panels und zuvor hoher Helligkeit auf ein Aufblitzen achten. Kurzen Fade, 30 Minuten und die längste angebotene Dauer messen. Telefon nach dem Befehl trennen, Zwischenhelligkeit und Zielzeit erfassen. D erhält die bestätigten Hardware-Dauern und Kurven.
- **Unabhängiger Versuch:** Einen benannten Testzeitplan in der Nanoleaf-App mit ausgeschaltetem Telefon und danach im LAN ohne Internet bei isolierten Automationszentralen prüfen. Testzeitplan entfernen. Separat klären, ob die öffentliche API ein einzelnes app-eigenes Vorkommnis erstellen, identifizieren, ersetzen und löschen kann. Beide Befunde mit Firmware festhalten. Android übernimmt die Zeitplanung für Version 1.

### Agent C · Android-Wecker und zuverlässige Zustellung

- **Eigene Dateien:** `alarm/`, `sync/`, Receiver, Worker und zugehörige Tests.
- **Erste Lieferung:** Den Zeitstempel von `AlarmManager.getNextAlarmClock()` für D bereitstellen. Auf dem Samsung-Gerät 07:00 anlegen, auf 07:30 verschieben, einen früheren Wecker hinzufügen und beide einzeln deaktivieren. Änderungen im Hintergrund und nach gewöhnlichem Prozessende wiederholen. Erwartete Zeit, beobachtete Zeit und Erkennungsverzögerung erfassen.
- **Danach:** Bei Start, Rückkehr zur App, geänderten Einstellungen, Neustart und erstem Entsperren, Zeit- oder Zonenwechsel sowie erteiltem exakten Alarmzugriff neu planen. `ACTION_NEXT_ALARM_CLOCK_CHANGED` zur Laufzeit empfangen. Bei aktivierter Synchronisierung einen eindeutigen periodischen WorkManager-Abgleich für verpasste Änderungen führen. Bei deaktivierter Synchronisierung diesen Abgleich beenden.
- **Zustellung:** Höchstens einen ausstehenden Start mit explizitem, unveränderlichem `PendingIntent` und `setExactAndAllowWhileIdle(RTC_WAKEUP, …)` halten. Zugriff vorher mit `canScheduleExactAlarms()` prüfen. Bei deaktivierter Synchronisierung oder fehlendem Wecker den Start löschen. Neuplanung und Zustellung serialisieren. Direkt vor dem Lichtbefehl Wecker, Revision, Aktivierung und gespeicherten Zustellstatus prüfen. Veraltete Zustellung verwerfen und neu planen. Die Restdauer zum Zustellzeitpunkt berechnen. Zeitlimits am Receiver-Budget ausrichten. Etwaige Wiederholungen enden spätestens am Weckzeitpunkt. Nach erfolgreichem Start haben manuelle Lichtänderungen Vorrang.
- **Abnahme:** Mit steuerbarer Uhr und mitzählendem Canvas-Doppel prüfen, dass ein regulärer Start genau einen Fade auslöst und eine überholte, doppelte oder nach Deaktivierung zugestellte Auslösung keinen weiteren. Nach Prozessneustart den gespeicherten Zustand einbeziehen.

### Agent D · Bedienung und Einrichtung

- **Eigene Dateien:** `ui/`, UI-Strings, Compose-Tests und Einrichtungsanleitung. A bindet den von D gelieferten Hauptbildschirm in die Activity ein.
- **Erste Lieferung:** Eine Ansicht für den gemeldeten Wecker, manuelle IP-Eingabe, Kopplung und eine eigene Schaltfläche für den Hardwaretest. Die Vorschau läuft vollständig auf dem Bildschirm. Beide Wege mit simulierten Zuständen bedienbar machen.
- **Danach:** Synchronisierung, gekoppeltes Gerät, Weckzeit, berechneten Start und letzten Ausgang anzeigen. Morgenfilter von 04:00 einschließlich bis 11:00 ausschließlich, Vorlauf 5–60 Minuten in 5-Minuten-Schritten (Standard 30), Starthelligkeit 1–20 % und Zielhelligkeit 20–100 % in 5er-Schritten umsetzen. Bestätigte Grenzen aus Bs Messungen bei Hardwareoptionen berücksichtigen und erklären. Eine zusätzliche sanfte Kurve bleibt eine spätere Erweiterung nach Geräteprüfung.
- **Abnahme:** Sichtbare Zustände für fehlenden oder ausgefilterten Wecker, fehlenden exakten Alarmzugriff, fehlenden LAN-Zugriff, unerreichbaren Controller und ungültiges Token prüfen. Passende Aktion anbieten, etwa Systemzugriff öffnen, neu suchen oder koppeln. Die Anleitung führt von der Kopplung bis zum ersten Morgen und erläutert, dass das Telefon beim Start eingeschaltet sein und Canvas erreichen muss.

## Gemeinsame Abnahme

| Prüfung | Erwartung | Verantwortlich |
|---|---|---|
| Gesperrtes Telefon, 07:00-Wecker, 30 Minuten Vorlauf | Panels starten um 06:30 gedimmt, erreichen um 07:00 die Zielhelligkeit und Samsung Clock klingelt. Tatsächliche Zeiten und Starthelligkeit festhalten. | B + C |
| Wecker vor 06:30 auf 07:30 verschoben | Die alte Zustellung um 06:30 sendet keinen Befehl. Der neue Start liegt bei 07:00. | C |
| Einziger Wecker gelöscht oder Sync ausgeschaltet | Auch eine bereits eingereihte Zustellung schaltet das Licht nicht ein. | C |
| Aktivierung um 06:50, Wecker um 07:00 | Ein 10-Minuten-Fade. Erneutes Öffnen und doppelte Zustellung starten ihn kein zweites Mal. | A + C |
| Morgenfilter, mehrere Wecker | 04:10 erlaubt einen Start um 03:40. Ein zuerst gemeldeter 03:00-Wecker erscheint als ausgefiltert. Sobald Android 07:00 meldet, wird neu geplant. | A + D |
| Wecker bei beendetem Prozess geändert | Alte Zustellung unterdrückt. Bei einem früheren neuen Wecker Verzögerung und verkürzten oder verpassten Fade erfassen. | C |
| Neustart, erstes Entsperren, Zeitumstellung, Zugriffsentzug | Aus aktuellem Zustand neu planen. Bei doppelter Ortszeit den jeweiligen Zeitpunkt prüfen. Fehlender Zugriff wird sichtbar. | A + C + D |
| WLAN getrennt, IP gewechselt, Token abgewiesen | Ursache sichtbar, passende Wiederherstellung möglich, kein nachgeholter Start nach der Weckzeit. | B + C + D |

A führt am integrierten Stand `./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest` aus. Für Geräte- und Compose-Tests API 36 (Mindest-SDK) und API 37 (Ziel-SDK) einplanen. Auf verfügbaren Geräten oder Emulatoren laufen sie über `./gradlew :app:connectedDebugAndroidTest`. Im Abnahmeprotokoll stehen je Fall Soll, Ist und Prüfumgebung. Für physische Versuche gehören Telefonmodell, Android- und Samsung-Clock-Version sowie Canvas-Firmware dazu. Ein simulierter Erfolg und ein am Gerät gemessenes Ergebnis erhalten getrennte Einträge. Ohne Hardware bleiben die betroffenen Geräteprüfungen als **ungetestet** markiert.
