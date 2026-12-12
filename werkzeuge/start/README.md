# Startanleitung Team 2 (T2-20)

> Verantwortlich: Saifudin Mohammadi

Mit diesen Skripten kann jeder im Team die Tests laufen lassen und die Modelle auf CIB seven deployen. Es braucht **kein Git, kein Java, kein Maven und kein Docker**. Beim ersten Start laden die Skripte Java 21, Maven 3.9.11 und CIB seven Run 3.0.0 portabel nach `Dokumente\DPE-Werkzeuge`.

## Voraussetzungen
- Windows 10 oder 11 mit Internet
- Das Repo als Ordner auf dem PC: auf GitHub **Code → Download ZIP**, entpacken (oder `git clone`)

## 1. Tests ausführen
1. Im Repo-Ordner `werkzeuge\start` auf **`tests_starten.cmd`** doppelklicken.
   - Falls Windows warnt: „Weitere Informationen“ → „Trotzdem ausführen“.
2. Warten. Beim ersten Mal dauert es 10–15 Minuten (Downloads), danach etwa 1 Minute.
3. Ergebnis: `testergebnis.txt` auf dem Desktop.

Erwartet:

| Prüfung | Ergebnis |
|---|---|
| `werkzeuge/dmn-test` | 6 Tests, BUILD SUCCESS |
| `werkzeuge/endzustand-test` | 16 Tests (jeder Endzustand eine Zeile `OK  End_…`), BUILD SUCCESS |
| `code/team2` | RechnerTest 5 Tests, BUILD SUCCESS |

## 2. CIB seven starten und Modelle deployen
1. In `werkzeuge\start` auf **`cib_starten.cmd`** doppelklicken.
2. Es öffnet sich ein zweites Fenster, in dem CIB seven läuft. **Dieses Fenster offen lassen.**
3. Das Skript deployt alle 6 BPMN- und 3 DMN-Dateien aus `prozesse/team2` und startet eine Instanz mit Business Key `PH-0001:TP-M` über die Nachricht `PflegeApp_Bestandsmeldung_Team2`.
4. Ergebnis: `cib_ergebnis.txt` auf dem Desktop.

Erwartet: 6 Prozesse, 3 DMN und das Antwort-Skript deployt, Instanz gestartet. „Laufenden Vorgang prüfen“ ruft per HTTP-Konnektor den REST-Dienst `prozesslogik` (Port 8092) auf. Läuft der Dienst nicht, zeigt das Skript nach 3 Versuchen einen Incident an. Das ist dann richtig so. Weiter läuft die Instanz, wenn `code/team2/prozesslogik` läuft (braucht die Datenbank).

## 3. Cockpit ansehen
- Im Browser `http://localhost:8080` öffnen (CIB-seven-Fenster muss offen sein).
- Anmelden mit `demo` / `demo` (Standard der lokalen Installation).
- Cockpit → Prozesse → `T2_Materialversorgung`: Dort steht die wartende Instanz im Diagramm.
- `invoice` und `ReviewInvoice` sind das Beispiel, das CIB seven mitbringt.

## 4. Ganze Anwendung für die Demo starten (T2-33)

> Verantwortlich: Mohammed

Startet MySQL, ActiveMQ, CIB seven, alle fünf Module (`prozesslogik`, `benachrichtigung`, `persistenz`, `integration`, `eventing`) und deployt alle BPMN-, DMN- und JS-Dateien aus `prozesse/team2`.

Voraussetzungen: Docker Desktop läuft, die Container `team2-mysql` und `activemq` gibt es schon, und der Werkzeug-Ordner enthält JDK, Maven und `cibseven-run`. Gesucht wird in `DPE_WERKZEUGE`, `Dokumente\DPE-Werkzeuge` und `Dokumente\Master\DPE\Werkzeuge`, alternativ mit `-Werkzeuge <Pfad>`.

1. `team2.env.beispiel` nach `<Werkzeuge>\team2.env` kopieren und Passwörter eintragen. Die Datei kommt **nicht** ins Repo.
   `ACTIVEMQ_USER` und `ACTIVEMQ_PASSWORD` müssen gesetzt sein: CIB seven liest sie für die Sendeschritte (HTTP-Konnektor an die ActiveMQ-REST-API). Das Skript lädt `team2.env`, **bevor** es CIB seven startet. Wer CIB seven von Hand startet, muss die beiden Variablen vorher selbst setzen, sonst antwortet ActiveMQ mit 401.
2. Auf `team2_starten.cmd` doppelklicken oder `.\werkzeuge\start\team2_start.ps1` ausführen. Mit `-Bauen` werden alle Module vorher neu gebaut, fehlende Jars baut das Skript immer.
3. Jede Komponente meldet sich mit `OK` oder `FEHLER`. Die Logs liegen in `<Werkzeuge>\logs`.
4. Zum Stoppen: `.\werkzeuge\start\team2_stop.ps1`. Das Skript beendet nur die Team-2-Module, CIB seven und die beiden Container.

## Probleme
| Problem | Lösung |
|---|---|
| Fenster schließt sich sofort | Nicht die `.ps1` doppelklicken, sondern die `.cmd`-Datei |
| „CIB seven antwortet nicht“ | Läuft schon etwas auf Port 8080? Anderes Programm beenden und neu starten |
| Deploy meldet weniger als 6 Prozesse | `cib_ergebnis.txt` zeigt die Antwort der Engine, damit ins Team |
| Alles neu laden | Ordner `Dokumente\DPE-Werkzeuge` löschen und Skript neu starten |
