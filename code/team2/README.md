# Team 2 – Code (Maven-Projekt, Story T2-02)

> Verantwortlich: Saifudin Mohammadi (von Mohammed übernommen).

| Modul | Inhalt | Stories | Verantwortlich |
|---|---|---|---|
| `benachrichtigung` | Benachrichtigungs-Worker (Freigabeanfrage, Lieferbestätigung, Ergebnis) | T2-11 | Saifudin |
| `prozesslogik` | Worker für Vorgang prüfen, Reichweite, Vorschlag, Ersatzoption, Bestand fortschreiben | T2-07, T2-08, T2-10 | Saifudin (übernommen) |
| `persistenz` | Datenmodell (JPA/Panache, MySQL), App-Simulation `POST /bestand` | T2-03, T2-04 (T2-05, T2-12 folgen) | Erion |
| `integration` | Camel: liest die ActiveMQ-Queue `Team2_Bestellung_Lieferant` (dort legt „Bestellung übermitteln“ die Bestellung per HTTP-Connector ab, Deck 09 Folie 19–21), verteilt per CBR, wandelt XML ↔ JSON; Lieferant-Simulation: Lieferanten-Nachrichten aus der Queue per `POST /message` an die wartende Instanz | T2-14, T2-15, T2-16, T2-17 | Amar |
| `eventing` | Esper: erkennt Verbrauchssprünge in Bestandsereignissen | T2-18 | Mohammed |

```bash
cd code/team2
mvn package            # alle Module bauen
mvn -pl prozesslogik quarkus:dev
```

Tests der Modelle (ohne Code): `werkzeuge/dmn-test` (DMN) und `werkzeuge/endzustand-test` (alle Endzustände).
