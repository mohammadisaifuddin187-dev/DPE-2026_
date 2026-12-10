# Postman-Collection Team 2

> Verantwortlich: Amar

`Team2.postman_collection.json` simuliert die Nachrichten der fremden Systeme (Lieferant, Pflege-App), so wie Prof. Stiehl Postman einsetzt:

| Wie | Folie |
|---|---|
| Prozess starten / Nachricht korrelieren: `POST /engine-rest/message` | Deck 08a, Folie 6 |
| Nachricht eines Backend-Systems per Postman in die JMS-Queue schreiben (ActiveMQ-REST-API, Basic Auth) | Projektvorgaben Pflichtpunkt 4, Deck 09 Folie 19–21 |
| Camel liest die Queue und leitet an den wartenden Prozess weiter | Projektvorgaben Pflichtpunkt 5, Deck 10 Folie 38 |

## Einrichten (einmal, 2 Minuten)

1. Postman öffnen → **Import** → Datei `werkzeuge/postman/Team2.postman_collection.json`.
2. Die Variablen stehen in der Collection (Reiter **Variables**): `engine`, `activemq`, `activemqUser` / `activemqPasswort` (lokal `admin` / `admin`), `businessKey` (`PH-0001:TP-M`).

Laufen müssen: CIB seven (Modelle deployt, z. B. `python3 werkzeuge/pfade/pfad.py einrichten`), MySQL, ActiveMQ, `prozesslogik`, `benachrichtigung` und `integration` (Camel); für die Bestandsmeldung über die App zusätzlich `persistenz`.

## Happy Path (ca. 5 Minuten)

Bestand vorher auf 30 setzen (dann wird bestellt).

| # | Anfrage | Was passiert |
|---|---|---|
| 1 | `1 … / Bestand manuell gemeldet (Start)` | Prozess läuft bis „Bestellung übermitteln“: Bestellung per HTTP-Konnektor in die Queue (T2-14), Camel legt sie als XML bei LF-0001 ab (T2-15). Wartet auf „Bestellantwort empfangen“ |
| 2 | `3 … / Bestellantwort BESTAETIGT` (oder die XML-Variante) | Queue → Camel → `POST /message` (T2-16). Wartet auf „Versandmeldung empfangen“ |
| 3 | `3 … / Versandmeldung` | Wartet auf „Lieferbestätigung empfangen“ |
| 4 | `4 … / Lieferbestätigung RICHTIG` | Ende „Nachversorgung abgeschlossen“ |
| 5 | `5 … / Incidents` | `[]` |

**Ersatz-Pfad:** Bei Schritt 2 `Bestellantwort NICHT_VERFUEGBAR` → das Ersatzprodukt braucht die Zustimmung der Pflegeperson → `Kundenentscheidung FREIGEBEN` → zweite Bestellung (`TP-M-PLUS`, `bestellversuch` 2) → weiter mit Schritt 2.

**Nur Camel testen (ohne Prozess):** Ordner `2 …`: LF-0001 → XML-Datei, LF-0002 → JSON-Datei, unbekannt → `abgelehnt`.

## Pflege-App (T2-12, Erion)

Ordner `4 Pflege-App antwortet (T2-12, über Queue und Camel)`: Die Antworten gehen in die Queues
`PflegeApp_Kundenentscheidung_Team2` bzw. `PflegeApp_Lieferbestaetigung_Team2`, Camel (`integration`) stellt sie per
`POST /message` zu. Zugeordnet wird über die `vorgangId`:

1. `vorgangId holen (1/2)` und `(2/2)` ausführen. Die `vorgangId` des laufenden Vorgangs steht danach in den
   Collection-Variablen. **Bei jedem neuen Vorgang neu holen**, sonst passt sie nicht (Nachricht landet in
   `camel-daten/fehler/`). Ist die Variable leer, ordnet Camel über `businessKey` zu.
2. Dann die gewünschte Antwort schicken, z. B. `Kundenentscheidung FREIGEBEN` oder `Lieferbestätigung RICHTIG`.

Bestand über die App melden: `1 … / Bestand melden über die Pflege-App (Queue → Camel → persistenz, T2-12)`. Dafür muss
zusätzlich `persistenz` laufen (Port 8093). Ohne Camel geht es weiter direkt an die Engine: Ordner `4b`.

## Team 3 (T2-17, ca. 5 Minuten je Weg)

Team 3 simulieren wir selbst (Stiehl: erst die eigenen Prozesse durchlaufen lassen). Aufträge an Team 3 legt der Stub als Datei in `camel-daten/team3-simulation/` ab, die Antwort schickst du mit Postman.

| Weg | Anfragen der Reihe nach | Erwartet |
|---|---|---|
| Klärung | `1 / Start` → `3 / Bestellantwort BESTAETIGT` → `3 / Versandmeldung` → `4 / Lieferbestätigung FALSCH` → `6 / Klärungsergebnis NACHLIEFERUNG_BESTAETIGT` (oder `NICHT_GEKLAERT`) | Datei `Team2_Team3_Klaerungsauftrag-….json`, Ende „Nachversorgung abgeschlossen“ (bzw. „Lieferung ungeklärt“) |
| Nachfassen | `1 / Start` → `7 / Wartende Frist suchen` → `7 / Frist jetzt ablaufen lassen` → weiter wie im Happy Path ab `3 / Bestellantwort` | Datei `Team2_Team3_Nachfassauftrag-….json`, Instanz wartet wieder auf „Bestellantwort empfangen“ |

Ordner 7 klappt bei jeder Frist (Kundenentscheidung, Bestellantwort, Versandmeldung, Lieferbestätigung, Klärung). Lokal sollte nur eine Instanz laufen.

## Technische Fehler (T2-25, ca. 10 Minuten)

**Doppelte Nachricht:** Happy Path bis „Versandmeldung empfangen“, dann statt `3 / Versandmeldung` den Ordner `8 …` der Reihe nach: `Versandmeldung mit neuer ereignisId` → `Dieselbe Versandmeldung noch einmal (Duplikat)`. Erwartet im Log von `integration`: `⚠ Doppelte Nachricht aus Lieferant_Versandmeldung_Team2 (ereignisId …) verworfen`. Die Instanz wartet weiter auf „Lieferbestätigung empfangen“, in `camel-daten/fehler/` kommt nichts dazu. Camel erkennt Duplikate an der `ereignisId` (Ereignisrahmen 6.5), auch beim Klärungsergebnis von Team 3. Nachrichten ohne `ereignisId` gehen immer durch.

**Übermittlung fehlgeschlagen:** ActiveMQ lehnt die Nachricht ab (z. B. falsches Passwort, HTTP 401). Lokal: `~/Desktop/DPE/dpe.sh amq-sperren` (tauscht das admin-Passwort im Container). Dann `1 / Start`: „Bestellung übermitteln“ versucht es 3-mal (je 10 s), danach geht der Prozess über die Error-Boundary „Übermittlung fehlgeschlagen“ zur Aufgabe „Bestellübermittlung prüfen“ (Tasklist, Gruppe `itbetrieb`, mit Fehlermeldung). `dpe.sh amq-freigeben`, Aufgabe abschließen → die Bestellung geht erneut raus, weiter wie im Happy Path. Genauso bei „Nachfassen beauftragen“ (2×) und „Klärung beauftragen“.
Ist ActiveMQ gar nicht erreichbar (Container aus), wirft schon der HTTP-Konnektor: dann bleibt es bei 3 Wiederholungen und einem Incident im Cockpit (dort nach dem Start von ActiveMQ „Retry“).

## Wenn etwas nicht klappt

| Was du siehst | Ursache |
|---|---|
| Queue-Anfrage HTTP 401 | Benutzer/Passwort von ActiveMQ falsch (Variablen `activemqUser`, `activemqPasswort`) |
| Queue-Anfrage HTTP 200, aber der Prozess läuft nicht weiter | Keine Instanz wartet gerade auf diese Nachricht (z. B. Reihenfolge vertauscht). Camel legt die Nachricht in `camel-daten/fehler/` ab, im Log von `integration` steht `HTTP 400` |
| Engine-Anfrage HTTP 400 `Cannot correlate message` | Gleiche Ursache, direkt von der Engine gemeldet |
