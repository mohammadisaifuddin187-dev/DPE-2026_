# Team 2 – REST-Dienst der Prozesslogik (Stories T2-07, T2-08, T2-10, Umbau T2-28)

> Verantwortlich: Saifudin Mohammadi (von Mohammed übernommen).
>
> **Status:** Umbau von External Task auf REST-Dienst (T2-28). Noch nicht gegen eine laufende Engine getestet.

## So wird es aufgerufen (Stiehl 07 Folie 36 „Fall 1“, 06 Folien 52–60)

Service-Aufgabe im BPMN → **HTTP-Konnektor** (POST, JSON) → dieser REST-Dienst → Geschäftslogik (`ProzesslogikService`, `Rechner`) → JPA → MySQL.
Die Antwort (JSON) übernimmt das Skript `prozesse/team2/t2_antwort_uebernehmen.js` als Prozessvariablen.
Fehler (HTTP 400/500) → die Engine wiederholt die Aufgabe dreimal (`R3/PT10S`), danach Incident im Cockpit.

## Endpunkte (Port 8092)

| Endpunkt | Im Modell | Liest | Setzt |
|---|---|---|---|
| `POST /prozesslogik/vorgang-pruefen` | Hauptprozess „Laufenden Vorgang prüfen“ | Business Key | `vorgangOffen` (läuft schon eine Instanz mit gleichem Key? REST `process-instance/count`) |
| `POST /prozesslogik/reichweite-berechnen` | Hauptprozess „Verbrauch und Reichweite berechnen“ | Versorgungsprofil, letzte 2 Bestände | `istBestand`, `bestandMenge`, `verbrauchProTag`, `tageBisPruefung`, `lieferzeitTage`, `mindestbestand`, `zielbestand`, `verbrauchssprung`, `reichweiteTage` (Eingaben der DMN „Nachversorgungsbedarf“) |
| `POST /prozesslogik/vorschlag-erstellen` | Bestellfreigabe „Produkt und Menge vorschlagen“ | Profil, Produkt, Bestand, `ersatzGrund`, `anzahlVorschlaege` | `bestellvorschlag` (JSON), `produktHinterlegt`, `produktGewechselt`, `lieferantGewechselt`, `preisGesamt`, `preisgrenze`, `bestellmenge`, `zielbestand`, `freigabeHandlung`, `freigabeFolgen` (Eingaben der DMN „Berechtigungsregel“) |
| `POST /prozesslogik/ersatzoption-pruefen` | Bestellabwicklung „Ersatzoption prüfen“ | `bestellvorschlag`, `anzahlBestellversuche` | `ersatzMoeglich` (Ersatz hinterlegt, verfügbar, höchstens 2 Versuche) |
| `POST /prozesslogik/bestand-fortschreiben` | Hauptprozess „Bestand und Verbrauch fortschreiben“ | `bestellvorschlag` | neuer Bestandseintrag, `istBestand`, `reichweiteTage` |

Die beiden Regelaufgaben laufen als DMN direkt in der Engine (`decisionRef`), dafür gibt es keinen REST-Aufruf.

## Regeln (Projektannahmen)
- Bestellmenge = Zielbestand − Ist-Bestand, aufgerundet auf volle Packungen
- Verbrauchssprung, wenn der beobachtete Verbrauch zwischen den letzten zwei Bestandseinträgen ≥ 1,5 × Verbrauchsannahme ist
- Ersatzprodukt beim 2. Vorschlag (Änderungswunsch) oder wenn `ersatzGrund` gesetzt ist, nur die im Profil hinterlegte Option
- Haushalt und Produkt kommen aus den Variablen oder aus dem Business Key `PH-0001:TP-M`. **Jede Instanz muss mit Business Key starten.**

## Testen ohne Engine (Postman oder curl)
```bash
curl -X POST http://localhost:8092/prozesslogik/reichweite-berechnen \
  -H "Content-Type: application/json" -d '{"businessKey":"PH-0001:TP-M"}'
```

## Starten
```bash
export DB_URL=jdbc:mysql://localhost:3306/team2 DB_USER=team2 DB_PASSWORD=<lokal>
export ENGINE_REST_URL=http://localhost:8080/engine-rest
mysql -u team2 -p team2 < ../../../testdaten/team2/T2_Testdaten.sql
cd code/team2 && mvn install -DskipTests && mvn -pl prozesslogik quarkus:dev
```

## Abstimmen
- **Erion (T2-03):** Die Entities `Versorgungsprofil`, `Produkt`, `Lieferant`, `Bestand` (Tabellen wie in den Testdaten) gehören später ins Modul `persistenz`.
- **Amar (T2-14):** `bestellvorschlag` ist ein JSON-String mit `produktId`, `produktName`, `lieferantId`, `packungen`, `stueck`, `preisGesamt`.
