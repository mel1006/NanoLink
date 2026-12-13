# NanoLink einrichten

NanoLink steuert einen Nanoleaf Canvas im lokalen WLAN. Für das Klingeln ist weiterhin deine Wecker-App zuständig. NanoLink zeigt den jeweils nächsten Wecker, den Android meldet. Der Eintrag kann auch aus einer anderen Wecker-App als Samsung Clock stammen.

## Canvas koppeln

1. Öffne NanoLink auf einem Telefon mit Android 16 oder neuer. Verbinde Telefon und Canvas mit demselben lokalen WLAN und öffne **Einrichtung & Diagnose**.
2. Wenn NanoLink den Netzwerkzugriff anfordert, tippe auf **Netzwerkzugriff erlauben**. Ab Android 17 fragt das System diese Berechtigung ab. Nach einem dauerhaft abgelehnten Zugriff führt dieselbe Schaltfläche in die App-Einstellungen. [Android-Dokumentation zum lokalen Netzwerk](https://developer.android.com/privacy-and-security/local-network-permission)
3. Tippe auf **Im WLAN suchen** und wähle deinen Canvas aus, um seine Adresse zu übernehmen. Du kannst die lokale IP-Adresse auch direkt eingeben, etwa die Adresse aus der Geräteliste deines Routers.
4. Halte die Ein/Aus-Taste am Canvas etwa fünf bis sieben Sekunden gedrückt, bis die LED blinkt. Tippe in NanoLink während des Kopplungsfensters auf **Koppeln**. Nach erfolgreicher Kopplung erscheinen Name, Modell, Firmware und IP-Adresse. [Nanoleaf-Anleitung zur API-Kopplung](https://support.nanoleaf.me/hc/en-us/articles/41108368751892-API-Authentication-Security)
5. Tippe auf **Licht am Canvas testen**. Der Test schaltet die Panels in Warmweiß (2700 K) mit 20 % Helligkeit ein. Richte das Licht danach am Canvas oder in der Nanoleaf-App wieder wie gewünscht ein.

## Den ersten Morgen vorbereiten

1. Stelle den Wecker in Samsung Clock, zum Beispiel auf 07:00. Prüfe, ob NanoLink ihn im Reiter **Aufwachlicht** unter **Nächster Android-Wecker** anzeigt.
2. Tippe bei Bedarf unter **Einrichtung & Diagnose** auf **Exakte Alarme erlauben** und erteile NanoLink den Zugriff in den Android-Einstellungen. Kehre danach zur App zurück. [Android-Dokumentation zu exakten Alarmen](https://developer.android.com/develop/background-work/services/alarms)
3. Wähle im Reiter **Aufwachlicht** den Vorlauf (5–60 Minuten in 5-Minuten-Schritten), die Starthelligkeit (1–20 %) und die Zielhelligkeit (20–100 % in 5er-Schritten). Bei jedem Weckstart setzt NanoLink die Farbe auf Warmweiß (2700 K). Während des Aufhellens bleibt die Farbtemperatur konstant. In der **Bildschirmvorschau** siehst du die gewählte Aufhellung in wenigen Sekunden. Die Vorschau steuert keine Panels.
4. Schalte **Synchronisierung** ein und prüfe den angezeigten **Lichtstart**. Bei einem Wecker um 07:00 und dem Standardvorlauf von 30 Minuten liegt der Start um 06:30. Aktivierst du den Ablauf erst um 06:50, bleiben für die Aufhellung zehn Minuten.
5. Lass das Telefon zum Lichtstart eingeschaltet und mit dem WLAN verbunden. Es muss den Canvas in diesem Moment erreichen können. Nach einem Neustart entsperre das Telefon einmal. Unter **Einrichtung & Diagnose → Letztes Ergebnis** siehst du den Ausgang eines Zustellversuchs.

Mit **Nur morgens** gilt das Fenster für die Weckzeit von 04:00 einschließlich bis 11:00 ausschließlich. Bei einem Wecker um 04:10 und 30 Minuten Vorlauf beginnt der Lichtstart um 03:40. Meldet Android zuerst einen Wecker um 03:00, zeigt NanoLink ihn als ausgefiltert an und wartet auf eine neue Meldung. Änderungen bei beendetem App-Prozess können verzögert erkannt werden. Die verbleibende Zeit bis zum Wecker bestimmt dann die Fade-Dauer. Am oder nach dem Weckzeitpunkt entfällt der Lichtstart.

## Fehler beheben

- **Kein Wecker gemeldet** – Prüfe, ob in deiner Wecker-App ein Wecker aktiv ist. Nach einer Änderung kannst du NanoLink öffnen, um die aktuelle Android-Meldung anzuzeigen.
- **Exakte Alarme oder Netzwerkzugriff fehlen** – Erteile den angezeigten Zugriff und prüfe nach der Rückkehr zur App den Status.
- **Canvas ist nicht erreichbar** – Prüfe Strom und WLAN. Suche erneut nach dem Canvas und prüfe die angezeigte Adresse. Bei einer geänderten IP öffne zuerst das Kopplungsfenster am Canvas und wähle dann den gefundenen Controller aus.
- **Kopplung abgewiesen** – Öffne das Kopplungsfenster und kopple erneut. Wenn ein anderer Controller unter der IP gefunden wird, prüfe die Adresse des gewünschten Canvas.

## Stand der Hardwareprüfung

Die einstellbaren 5 bis 60 Minuten sind der geplante Vorlauf. Die längste vom Canvas zuverlässig ausgeführte Fade-Dauer und der tatsächliche Helligkeitsverlauf sind ungetestet. Ebenso ungetestet sind das Einschalten aus zuvor hoher Helligkeit, das Erreichen der Zielhelligkeit nach 30 oder 60 Minuten und die Fortsetzung nach Trennen des Telefons. Die App bietet eine Bildschirmvorschau für die gewählten Helligkeiten. Ein angenommener Netzwerkbefehl bestätigt, dass der Canvas den Befehl entgegengenommen hat.

Auch die Weckerbeobachtung mit Samsung Clock auf einem physischen Telefon und die Zustellung bei gesperrtem Telefon mit echtem Canvas sind ungetestet. Für einen ersten Versuch bei Tageslicht kannst du den Wecker kurz voraus stellen, den angezeigten Lichtstart prüfen und den tatsächlichen Verlauf beobachten.
