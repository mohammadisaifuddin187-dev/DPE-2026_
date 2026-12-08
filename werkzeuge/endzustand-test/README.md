# Endzustand-Test (Story T2-06)

> Verantwortlich: Saifudin Mohammadi (von Mohammed übernommen).

Deployt alle 6 BPMN- und 2 DMN-Dateien in eine Camunda-7-Engine im Speicher (CIB seven ist ein Fork von Camunda 7) und spielt **jeden Endzustand des Hauptprozesses** durch: 16 Testfälle wie in `testdaten/team2` (TF01–TF16) plus 2 Fälle für die Prüfterminplanung (TF20, TF21: je fälligem Profil eine eigene Instanz, T2-30). Die REST-Dienste werden über einen Test-Konnektor simuliert (`TestHttpConnector`, gleiche Konnektor-ID `http-connector` wie in CIB seven), Nachrichten, Timer und asynchrone Jobs löst der Test selbst aus.

```bash
cd werkzeuge/endzustand-test
mvn test
```

Erwartet: 16 Tests grün, je Fall eine Zeile `OK  End_…`. **Noch nicht ausgeführt** (Maven war in der KI-Umgebung gesperrt) – bitte einmal lokal laufen lassen und das Ergebnis ins Issue #6 schreiben.
