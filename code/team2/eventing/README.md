# Team 2 – Eventing mit Esper (Story T2-18)

> Verantwortlich: Mohammed
>
> **Status:** Regel und Kette gebaut. Empfang im BPMN: eigener Prozess `T2_Verbrauchssprung` (Vorschlag, siehe unten). Die Quelle der Ereignisse (T2-37, Erion) fehlt noch.

## Ablauf

Queue `Team2_Bestandsereignis_Esper` → Camel → **Esper** → Queue `Esper_Verbrauchssprung_Team2` → Camel → `POST /engine-rest/message` → Prozess **`T2_Verbrauchssprung`**

## Empfang im BPMN (Vorschlag zu T2-18)

Der Widerspruch: Folie 39 (Deck 10) zeigt ein Nachrichten-Startereignis, T2-004 (Feedback Stiehl, Runde 1) schließt einen Esper-Start aus.

Lösung: Esper startet **nicht den Hauptprozess**, sondern einen eigenen Prozess wie den „Temperature Alert Process“ auf Folie 39:

Nachrichten-Start „Verbrauchssprung erkannt“ → Regelaufgabe „Verbrauchssprung bewerten“ (`T2_Verbrauchssprung.dmn`) → XOR → „Versorgungsprofil prüfen“ (ab 1,5-fach) oder „Beim Pflegehaushalt nachfragen“ (ab 2-fach) → getrennte Enden.

- T2-004 bleibt gültig: Der Hauptprozess startet weiter nur über Prüftermin, Bestandsmeldung und Bestandsunterschreitung.
- Esper erkennt ein Muster über mehrere Ereignisse (Deck 10 Folie 11 und 19), keinen einfachen Schwellwert. Dafür ist CEP gedacht.
- Die Reaktion steht sichtbar in einem BPMN-Prozess und nicht versteckt in einer Ereigniskette (Deck 06 Folie 29/30).
- Die Nachricht trägt `pflegehaushaltId`, `produktId`, `beobachteterVerbrauchProTag` und `annahmeProTag`, dazu den Business Key `PH-…:<Produkt>`. „Laufenden Vorgang prüfen“ zählt nur Instanzen von `T2_Materialversorgung`, deshalb blockiert die neue Instanz keinen Nachversorgungsvorgang.

| Klasse | Aufgabe | Skript (Deck 10) |
|---|---|---|
| `BestandEvent` | Ereignis | Folie 32 |
| `VerbrauchssprungSubscriber` | Regel (`getStatement`) und Reaktion (`update`) | Folie 34–35 |
| `SprungQueue` | Sprung per JMS in die Queue | Folie 36 |
| `SprungErkennung` | Esper starten, Regel und Subscriber anmelden | Folie 37 |
| `SprungNachrichtBody` | Camel-Processor, baut den Body für die Engine | Folie 38 |
| `EventingRoute`, `EventingService` | Routen, JSON → Ereignis, Fehlerbehandlung | Folie 38 |

## Regel (Projektannahmen)

`match_recognize` mit `pattern (A B* C)` je Haushalt und Produkt: Von A bis C liegen 1 bis 7 Tage, der Bestand steigt nie (sonst war es eine Lieferung), und der Verbrauch ist mindestens **1,5 × Verbrauchsannahme**. Faktor und Mindestdauer wie `Rechner.verbrauchssprung`. Gemeldete Ereignisse zählen nicht noch einmal. Hält der hohe Verbrauch an, kommt eine neue Meldung.

Der Zustand liegt nur im Speicher und ist nach einem Neustart leer.

## Abweichungen vom Skript

| Skript | Hier | Grund |
|---|---|---|
| Esper 7.1 | Esper 8.9, andere API für Start und Deploy | 7.1 läuft laut Folie 40 nur bis JDK 15, wir nutzen 17+ |
| Zufallsgenerator im Thread (Folie 33) | Ereignisse aus einer Queue | echte Bestandsmeldungen |
| Camel in eigenem Maven-Projekt (Folie 38) | ein Modul | T2-18 verlangt ein Modul `eventing` |
| `NON_PERSISTENT` | `PERSISTENT` | Sprung soll nicht verloren gehen |
| JSON als Textverkettung | Jackson | Sonderzeichen |
| Nachrichten-Startereignis (Folie 39) | Nachrichten-Start eines eigenen Prozesses `T2_Verbrauchssprung` | T2-004 schließt nur einen Esper-Start des Hauptprozesses aus |

## Ereignisformat (Vorschlag für T2-37)

```json
{"pflegehaushaltId":"PH-0001","produktId":"TP-M","menge":108,"zeitpunkt":"2026-12-02T08:00:00","verbrauchProTag":4}
```

`zeitpunkt` ist Ortszeit, `verbrauchProTag` ist die Annahme aus dem Versorgungsprofil.

## Fehler

Alles landet mit der ursprünglichen Nachricht in `Team2_Eventing_Fehler`: ungültige Ereignisse und 4xx/5xx der Engine sofort, eine nicht erreichbare Engine nach 3 Wiederholungen.

## Starten und testen

```bash
export ACTIVEMQ_USER=admin ACTIVEMQ_PASSWORD=<lokal>
cd code/team2
mvn -pl eventing package
java -jar eventing/target/quarkus-app/quarkus-run.jar
```

In der ActiveMQ-Konsole zwei Ereignisse an `Team2_Bestandsereignis_Esper` senden, Menge 120 und einen Tag später 108. Im Log steht „Verbrauchssprung erkannt“ mit 12 Stück/Tag.

## Offen

- **Erion (T2-37):** Ereignisse in die Queue legen.
- **Team:** Vorschlag `T2_Verbrauchssprung` abstimmen (Saifudin: Modell, Prüfstelle: wer bearbeitet die Aufgaben).
- **Saifudin:** `prozesslogik` berechnet `verbrauchssprung` für die Berechtigungsregel weiter selbst (einfacher Vergleich je Prüftermin). Esper meldet nur den Sprung über mehrere Ereignisse an `T2_Verbrauchssprung`, beide Wege stören sich nicht.
- **Alle (T2-27):** Esper steht unter GPL v2, unser Code unter MIT. Für die Lizenzhinweise klären.
