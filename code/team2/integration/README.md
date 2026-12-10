# Team 2 – Integration (T2-14, T2-15, T2-16)

> Verantwortlich: Amar

**T2-14:** „Bestellung übermitteln“ (`S_Bestellung` in `T2_Bestellabwicklung`) legt die Bestellung in die ActiveMQ-Queue **`Team2_Bestellung_Lieferant`**.
Das macht die **Engine selbst per HTTP-Connector**, genau wie in Deck 09, Folie 19–21 (Demo C05). Dafür gibt es keinen Java-Worker.
**T2-15:** Camel (dieses Modul) liest die Queue und verteilt die Bestellung an den Lieferanten (Abschnitt [Camel (T2-15)](#camel-t2-15)).

## Wie die Nachricht in die Queue kommt

Die Sendeaufgabe ist im Modell so eingestellt (Implementation **Connector**, Connector-ID **`http-connector`**):

| Eingabe | Wert |
|---|---|
| `url` | `http://localhost:8161/api/message/Team2_Bestellung_Lieferant?type=queue` |
| `method` | `POST` |
| `headers` | `Content-Type: application/json`, `Authorization: Basic …` (Benutzer und Passwort aus `ACTIVEMQ_USER` / `ACTIVEMQ_PASSWORD` der Engine, nicht im Modell) |
| `payload` | JavaScript, baut das JSON unten aus den Prozessvariablen |
| Ausgabe | `t2Status = ${statusCode}`, `t2Antwort = ${response}` |

- Gebaut mit Saifudins Baukasten wie alle anderen Konnektoren: `rest=BESTELLUNG` in `werkzeuge/generator/modelle.py`. Änderungen dort machen, nicht nur in der BPMN-Datei.
- `asyncBefore` und Wiederholung `R3/PT10S`: Das Antwort-Skript `t2_antwort_uebernehmen.js` wirft bei allem außer HTTP 2xx. Die Engine versucht es dann noch zweimal, danach gibt es einen Incident im Cockpit.
- Queue-Name nach dem Schema `Sender_Nachricht_Empfänger` (Deck 07, Folie 40–42).

## Nachrichtenformat

Der Bestellvorschlag (Prozessvariable `bestellvorschlag`, setzt `t2-vorschlag-erstellen`) plus Business Key und Bestellversuch:

```json
{"businessKey":"PH-0001:TP-M","bestellversuch":1,"pflegehaushaltId":"PH-0001","produktId":"TP-M",
 "produktName":"Testprodukt M","lieferantId":"LF-0001","packungen":3,"stueck":90,"preisGesamt":74.7}
```

- **`businessKey`** muss mit: Die Antwort des Lieferanten (T2-16) wird darüber wieder der Instanz zugeordnet.
- **`bestellversuch`** = `anzahlBestellversuche`. Beim Ersatz-Pfad kommt eine zweite Nachricht mit `bestellversuch` 2 und dem Ersatzprodukt (`TP-M-PLUS`, 79,20 €).

## Testen: Schritt für Schritt (für alle im Team)

Ziel: Du siehst, dass „Bestellung übermitteln“ die Bestellung in ActiveMQ legt und Camel sie als Datei beim Lieferanten ablegt.
Dauer beim ersten Mal ca. 15 Minuten, danach 5 Minuten.

### Schritt 1: CIB seven und Modelle

Wie in [`werkzeuge/pfade/README.md`](../../../werkzeuge/pfade/README.md), Abschnitt 1. Die Engine muss ActiveMQ unter `localhost:8161` erreichen und `ACTIVEMQ_PASSWORD` kennen (wie bei Saifudins Pflege-App-Nachrichten).

Dann die Modelle deployen: im Camunda Modeler mit „Deploy“ (wie in Stiehls Demos) oder alle auf einmal im Ordner `werkzeuge/pfade` mit `python3 pfad.py einrichten` (Windows: `pfad einrichten`).

### Schritt 2: ActiveMQ starten (einmalig anlegen, danach nur starten)

```
docker run -d --name activemq -p 127.0.0.1:61616:61616 -p 127.0.0.1:8161:8161 apache/activemq-classic:5.18.7
```
Beim nächsten Mal reicht `docker start activemq`.

**Prüfen:** <http://localhost:8161/admin/queues.jsp> öffnet sich, Login **admin / admin**.

### Schritt 3: Prozess mit Postman starten

Postman-Collection importieren, siehe [`werkzeuge/postman/README.md`](../../../werkzeuge/postman/README.md). Bestand vorher auf 30 setzen (dann wird bestellt).

| Pfad | In Postman der Reihe nach Send | Erwartet in ActiveMQ |
|---|---|---|
| Happy Path | `1 / Bestand manuell gemeldet (Start)` | **+1** Nachricht, `bestellversuch` 1 |
| Ersatz | danach `3 / Bestellantwort NICHT_VERFUEGBAR` → `4 / Kundenentscheidung FREIGEBEN` | **+1** weitere Nachricht mit `bestellversuch` 2 und `TP-M-PLUS` |

**Prüfen:**
1. Im Cockpit (<http://localhost:8080>, demo/demo) bei der Instanz von `T2_Bestellabwicklung`: Token wartet bei „Bestellantwort empfangen“, kein Incident bei „Bestellung übermitteln“.
2. In der ActiveMQ-Konsole: Zeile `Team2_Bestellung_Lieferant`. Läuft Camel nicht, steigt **Number Of Pending Messages** (Seite neu laden; auf den Queue-Namen klicken, dann auf eine Nachricht: dort steht das JSON). Läuft Camel, steigt **Messages Dequeued** und es gibt eine neue Datei (Abschnitt Camel).

### Wenn etwas nicht klappt

| Was du siehst | Ursache | Lösung |
|---|---|---|
| Incident bei „Bestellung übermitteln“ mit `HTCL-02007 Unable to execute HTTP request` | ActiveMQ läuft nicht oder ist unter `localhost:8161` nicht erreichbar (z. B. Engine im Docker-Container) | ActiveMQ starten, im Cockpit den Incident mit „Retry“ erneut ausführen |
| Incident mit `REST-Dienst antwortet mit HTTP 401` | Benutzer oder Passwort falsch | `ACTIVEMQ_USER` / `ACTIVEMQ_PASSWORD` beim Start der Engine setzen |

## Getestet (T2-14)

- Siehe Pull Request (Stand nach dem Umbau auf Saifudins Konnektor-Baukasten).
- `stilcheck.py` und `logikcheck.py` sind grün.
- Unter Windows noch nicht getestet.

---

## Camel (T2-15)

Start mit `quarkus-run.jar` (Bauen wie unten). Aufbau wie Deck 09, Folie 44–46, Code in `BestellungRoute.java`.

### Was die Routen machen

**Route `t2-bestellung-cbr`:** liest `Team2_Bestellung_Lieferant` per JMS (`tcp://localhost:61616`) und verteilt per Content-Based Router nach `lieferantId`:

| `lieferantId` | Ziel (Ordner unter `camel-daten/`) | Format |
|---|---|---|
| `LF-0001` (Versorgungsdienst Beispiel, unser Testlieferant) | `lieferant-LF-0001/bestellung-<zeit>.xml` | **JSON → XML**, Wurzel `<bestellung>` |
| `LF-0002` (zweiter Lieferant, nur simuliert) | `lieferant-LF-0002/bestellung-<zeit>.json` | JSON unverändert |
| alles andere | `abgelehnt/bestellung-<zeit>.json` | wird **nicht ausgeliefert** (Filter nach Inhalt, Pflichtpunkt 3 der Projektvorgaben) |
| kein gültiges JSON | `fehler/<zeit>.txt` | Nachricht bleibt erhalten, im Log steht der Grund |

**Route `t2-xml-zu-json`:** Gegenrichtung. Jede `.xml`-Datei in `camel-daten/eingang-xml/` wird als JSON nach `camel-daten/ausgang-json/<name>.json` geschrieben, das Original wandert nach `eingang-xml/erledigt/`. Vorbereitung für T2-16 (Antwort des Lieferanten).

### Abweichungen von der Folie (und warum)

| Folie | Hier | Grund |
|---|---|---|
| `camel-xmljson` (`XmlJsonDataFormat`, Folie 44/45) | Jackson (`jackson-dataformat-xml`), Klasse `XmlJson` | `camel-xmljson` gibt es ab Camel 3 nicht mehr |
| `Main` + `ActiveMQConnectionFactory` (Folie 46) | Camel Quarkus startet die Routen | Konfiguration in `application.properties` wie bei den anderen Modulen |
| `jms:queue:…` | `activemq:queue:…` | Camel-Komponente für ActiveMQ Classic, intern dasselbe JMS |
| JSONPath `$.item[0][?(@.product == 'Car')]` | `$[?(@.lieferantId == 'LF-0001')]` | an unser Nachrichtenformat angepasst (die Bestellung ist ein einzelnes Objekt, kein Array) |

XML kennt keine Datentypen: Bei XML → JSON kommen Zahlen als Text zurück (`"packungen" : "3"`).

### Testen: Schritt für Schritt

Voraussetzung: Schritt 1–2 von oben (CIB seven, ActiveMQ). Dauer ca. 10 Minuten.

**Camel bauen und starten** (JDK 17 oder neuer, Maven), Fenster offen lassen:
```bash
cd code/team2
mvn -pl integration package
export ACTIVEMQ_PASSWORD=admin
java -jar integration/target/quarkus-app/quarkus-run.jar
```
Windows (cmd im Ordner `code\team2`, Java 21 und Maven aus `Dokumente\DPE-Werkzeuge`):
```
set W=%USERPROFILE%\Documents\DPE-Werkzeuge
for /d %d in ("%W%\jdk-21*") do set JAVA_HOME=%d
set PATH=%JAVA_HOME%\bin;%W%\apache-maven-3.9.11\bin;%PATH%
mvn -pl integration package
set ACTIVEMQ_PASSWORD=admin
java -jar integration\target\quarkus-app\quarkus-run.jar
```

**Prüfen, dass Camel läuft:**
- Im Log steht `Routes startup (total:2)`, darunter `Started t2-bestellung-cbr (activemq://queue:Team2_Bestellung_Lieferant)` und `Started t2-xml-zu-json (file://…/camel-daten/eingang-xml)`.
- In der ActiveMQ-Konsole (<http://localhost:8161/admin/queues.jsp>) steht bei `Team2_Bestellung_Lieferant`: **Number Of Consumers = 1**, **Pending Messages = 0**. Lagen vorher Nachrichten in der Queue, sind sie jetzt abgeholt.
- Der Ordner `camel-daten` liegt dort, wo du `java -jar` gestartet hast (ändern mit `CAMEL_ORDNER`).

| # | Was du tust | Was du erwartest |
|---|---|---|
| 1 | Happy Path mit Postman (wie Schritt 3 oben) | Neue Datei `lieferant-LF-0001/bestellung-….xml` mit `<produktId>TP-M</produktId>`, `<bestellversuch>1</bestellversuch>` |
| 2 | Ersatz-Pfad (wie Schritt 3 oben) | **2** neue XML-Dateien in `lieferant-LF-0001`, die zweite mit `TP-M-PLUS` und Versuch 2 |
| 3 | In der ActiveMQ-Konsole: Queues → `Team2_Bestellung_Lieferant` → **Send To**, Body `{"businessKey":"TEST:1","lieferantId":"LF-0002","packungen":1}` → Send | Neue Datei in `lieferant-LF-0002`, Inhalt unverändert JSON |
| 4 | Wie 3, aber `"lieferantId":"LF-9999"` | Neue Datei in `abgelehnt`, nicht beim Lieferanten |
| 5 | Wie 3, Body `das ist kein json` | Neue Datei in `fehler`, im Log `✗ Camel: …InvalidJsonException…` |
| 6 | Datei `antwort.xml` mit `<bestellantwort><status>BESTAETIGT</status><packungen>3</packungen></bestellantwort>` nach `camel-daten/eingang-xml/` legen | Nach ca. 1 s: `ausgang-json/antwort.json` = `{"status" : "BESTAETIGT", "packungen" : "3"}`, das Original liegt in `eingang-xml/erledigt/` |

Bei jedem Schritt erscheint die Pending-Zahl in der Konsole kurz und geht sofort wieder auf 0, weil Camel abholt.

### Was das Log zeigt

```
[debug] Camel: Nachricht aus Team2_Bestellung_Lieferant gelesen: {"businessKey":"PH-0001:TP-M",…,"lieferantId":"LF-0001",…}
[debug] CBR: lieferantId LF-0001 -> Lieferant spricht XML, wandle JSON -> XML
[debug] nach der Umwandlung:
<?xml version='1.0' encoding='UTF-8'?>
<bestellung> … </bestellung>
[debug] ✓ Datei geschrieben: …/camel-daten/lieferant-LF-0001/bestellung-20261128-181600-377.xml
```

Die Zeilen bedeuten der Reihe nach: Camel hat die Nachricht aus der Queue geholt (JMS funktioniert) → der CBR hat den Zweig gewählt → die Umwandlung hat geklappt → die Datei ist geschrieben.

### Wenn etwas nicht klappt

| Was du siehst | Ursache | Lösung |
|---|---|---|
| Programm startet nicht, `JmsPoolConnectionFactory` | Pool-Einstellung fehlt | `camel.component.activemq.use-pooled-connection=false` muss in `application.properties` stehen |
| Programm startet nicht, `Connection refused … 61616` | ActiveMQ läuft nicht oder Port 61616 nicht freigegeben | Schritt 2 (beim `docker run` beide Ports angeben) |
| Pending Messages steigt, Consumers = 0 | Camel hört nicht zu | Programm läuft nicht, Log ansehen |
| Leere Datei in `fehler`, Log `json string can not be null or empty` | Nachricht hatte keinen Body (z. B. curl ohne `Content-Type: application/json`) | mit Header senden |

| Variable | Standard |
|---|---|
| `ACTIVEMQ_JMS_URL` | `tcp://localhost:61616` |
| `CAMEL_ORDNER` | `camel-daten` (relativ zum Startordner) |

### Getestet (T2-15)

- `XmlJsonTest`: JSON → XML mit Wurzel `<bestellung>`, Hin- und Rückweg ergibt dieselben Werte, kaputte Eingaben werden gemeldet.
- Mit der Engine (Mac, CIB seven 2.2.0, ActiveMQ Classic 5.18.7, damals noch mit Saifudins Workern, heute HTTP-Konnektoren): Happy Path → XML-Datei bei `LF-0001`. Die 5 Bestellungen aus dem T2-14-Test (Versuch 1 und 2) hat Camel beim Start abgeholt. Zweige `LF-0002`, abgelehnt, fehler und XML → JSON per Testnachricht geprüft.
- Später: ein Ziel auf eine MySQL-Tabelle umstellen (sobald T2-03 fertig ist), Windows-Test.

---

## Lieferant-Simulation (T2-16)

Wie Projektvorgaben Pflichtpunkt 4 und 5 und Deck 10, Folie 38: Der simulierte Lieferant schreibt per **Postman** in eine Queue, Camel liest sie und schickt `POST /engine-rest/message`. Die wartende Empfangen-Aufgabe läuft weiter.

| Queue (= Nachrichtenname im BPMN) | wartet in | Inhalt (Beispiel) |
|---|---|---|
| `Lieferant_Bestellantwort_Team2` | „Bestellantwort empfangen“ (`T2_Bestellabwicklung`) | `{"businessKey":"PH-0001:TP-M","bestellantwortStatus":"BESTAETIGT"}` (oder `NICHT_VERFUEGBAR`) |
| `Lieferant_Versandmeldung_Team2` | „Versandmeldung empfangen“ (`T2_Lieferpruefung`) | `{"businessKey":"PH-0001:TP-M","lieferdatum":"2026-12-03"}` |

- **Route** `LieferantRoute.java`: eine Route je Queue. `businessKey` ordnet die Nachricht der Instanz zu, alle anderen Felder werden Prozessvariablen (mit Typ, wie auf der Folie). Zusätzlich kommt die ganze Nachricht als JSON-Text in `bestellung` (Bestellantwort) bzw. `lieferung` (Versandmeldung). Beide gibt der Teilprozess nach oben weiter, „Lieferbestätigung anfordern“ und der Liefernachweis an Team 1 schicken sie mit.
- **XML:** LF-0001 spricht XML. Beginnt die Nachricht mit `<`, wandelt Camel sie erst in JSON um (`XmlJson.xmlZuJson`, aus T2-15).
- **Fehler:** Wartet keine Instanz (Engine antwortet HTTP 400) oder ist die Engine aus, landet die Nachricht in `camel-daten/fehler/lieferant-….txt`. Nichts geht verloren.
- **Testen:** mit der Postman-Collection, Anleitung in [`werkzeuge/postman/README.md`](../../../werkzeuge/postman/README.md). `pfad.py` schickt diese zwei Nachrichten nicht mehr selbst (stehen in `ECHT`), sondern wartet, bis sie über Postman kommen.

### Getestet (T2-16)

- Mac, CIB seven Run 3.0.0 nativ, ActiveMQ Classic 5.18.7, `prozesslogik`, `benachrichtigung`, Camel. Alle Schritte nur mit den Anfragen aus der Postman-Collection.
- Happy Path: Start → Bestellung (XML bei LF-0001) → `BESTAETIGT` → Versandmeldung (als XML) → Lieferbestätigung → Ende „Nachversorgung abgeschlossen“, keine Incidents.
- Ersatz-Pfad: `NICHT_VERFUEGBAR` → Kundenentscheidung `FREIGEBEN` → zweite Bestellung `TP-M-PLUS`, `bestellversuch` 2 → `BESTAETIGT` (XML) → … → Ende „Nachversorgung abgeschlossen“.
- Nachricht ohne wartende Instanz → HTTP 400 → Datei in `camel-daten/fehler/`.
- `LieferantRouteTest`: 3 Tests (JSON, XML, ohne Business Key), Modul insgesamt 6 Tests grün.

## Pflege-App → Team 2 (T2-12)

> Verantwortlich: Erion Kelmendi (`PflegeAppEingangRoute.java`, `PflegeAppEingangRouteTest.java`)

Wie die Lieferant-Simulation: Die simulierte Pflege-App schreibt per **Postman** in eine Queue, Camel liest sie und gibt
sie an Team 2 weiter (Stiehl Deck 07, Folien 35 und 38). Queue-Name = Nachrichtenname im BPMN. Die Route liegt beim
Empfänger, also bei Team 2 (Deck 07, Folie 42).

| Queue | Ziel | Inhalt (Beispiel) |
|---|---|---|
| `PflegeApp_Kundenentscheidung_Team2` | `POST /engine-rest/message` → „Kundenentscheidung empfangen“ (`T2_Kundenentscheidung`) | `{"vorgangId":"VG-T2-…","entscheidung":"FREIGEBEN","kommentar":"passt so"}` |
| `PflegeApp_Lieferbestaetigung_Team2` | `POST /engine-rest/message` → „Lieferbestätigung empfangen“ (`T2_Lieferpruefung`) | `{"vorgangId":"VG-T2-…","lieferbefund":"RICHTIG"}` |
| `PflegeApp_Bestandsmeldung_Team2` | `POST /bestand` im Dienst `persistenz` (Port 8093) | `{"pflegehaushaltId":"PH-0001","produktId":"TP-M","menge":25}` |

- **Zuordnung:** über die `vorgangId` als Korrelationsschlüssel (T2-35). So landet eine verspätete Antwort auf eine
  alte Anfrage nicht im neuen Vorgang mit demselben Business Key. Fehlt die `vorgangId`, wird über `businessKey`
  zugeordnet.
- **Prüfung vorab:** `entscheidung` muss `FREIGEBEN`, `AENDERN`, `ABLEHNEN` oder `AUFSCHIEBEN` sein, `lieferbefund`
  `RICHTIG`, `TEILWEISE`, `FALSCH` oder `NICHT_GELIEFERT` (wie die Bedingungen an den Gateways). Alle übrigen Felder
  (z. B. `kommentar`, `bemerkung`) werden Prozessvariablen.
- **Bestandsmeldung:** Camel prüft nur, dass `pflegehaushaltId`, `produktId` und eine ganze Zahl `menge` da sind,
  und reicht genau diese drei Felder an `persistenz` weiter. Speichern, Esper-Ereignis (T2-37) und den Start
  (T2-05) erledigt `persistenz` („smart endpoints and dumb pipes“, Deck 06 Microservices, Folie 15).
- **Fehler:** Ungültige Nachricht, keine wartende Instanz (HTTP 400) oder Dienst nicht erreichbar → Datei
  `camel-daten/fehler/pflegeapp-….txt`. Doppelte Nachrichten mit gleicher `ereignisId` werden verworfen (T2-25,
  dieselbe Erkennung wie beim Lieferanten und bei Team 3: `LieferantRoute.doppelt`/`merken`).
- **Testen:** Postman-Collection, Ordner „4 Pflege-App antwortet (T2-12, über Queue und Camel)“. Die `vorgangId`
  holen die zwei Anfragen „vorgangId holen“ aus der Engine und speichern sie in der Collection.
- `PflegeAppEingangRouteTest`: 7 Tests (Zuordnung über vorgangId und Business Key, ungültige Werte,
  Bestandsmeldung, Duplikat über die gemeinsame Erkennung).

## T2-17 Team 3 (Stub + Rückweg)

Stiehl: erst die eigenen Prozesse durchlaufen lassen, die anderen Teams selbst simulieren. Aufbau wie T2-16 und die Team-1-Simulation.

| Richtung | Queue | Wer liest |
|---|---|---|
| „Nachfassen beauftragen“ (Kundenentscheidung, Bestellabwicklung) | `Team2_Team3_Nachfassauftrag` | **Stub** `Team3Route`, legt die Datei in `camel-daten/team3-simulation/` ab |
| „Klärung beauftragen“ (Lieferprüfung) | `Team2_Team3_Klaerungsauftrag` | dito |
| Klärungsergebnis zurück | `Team3_Klaerungsergebnis_Team2` | Camel → `POST /engine-rest/message` (bleibt auch mit dem echten Team 3) |

- Die Sende-Aufgaben nutzen den HTTP-Konnektor (`team3(...)` in `werkzeuge/generator/modelle.py`) mit dem Ereignisrahmen aus Integrationspaket 6.5, wie der Liefernachweis an Team 1. Vorher waren es External Tasks ohne Worker.
- **Austauschbar:** Liest Team 3 die Queues selbst, wird nur der Stub abgeschaltet: `TEAM3_SIMULATION=false` (`team2.team3-simulation.aktiv`). Am Prozess ändert sich nichts.
- Queue-Namen und Inhalt sind ein **Vorschlag** zur Abstimmung mit Team 3.
- Test mit Postman: `werkzeuge/postman/README.md`, Abschnitt Team 3. `Team3RouteTest`: Klärungsergebnis wird zum Message-Body.
