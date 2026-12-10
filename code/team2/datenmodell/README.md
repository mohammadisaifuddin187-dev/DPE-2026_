# Modul `datenmodell` (Story T2-36)

> Verantwortlich: Erion Kelmendi (Entities und Repositories aus T2-03). Zusammengelegt von Saifudin Mohammadi.

**Entscheidung (T2-36):** Alle JPA-Entities und Repositories liegen nur noch hier. `prozesslogik` und `persistenz`
binden das Modul als Abhängigkeit ein. Vorher waren `Bestand`, `Lieferant`, `Produkt` und `Versorgungsprofil` in beiden
Diensten doppelt abgebildet. Beide Dienste laufen weiter getrennt (Port 8092 und 8093), schreiben aber über dieselben Klassen
in dieselben Tabellen. Aufbau nach Stiehl 06 Folie 46/52: REST → Logik → JPA → Datenbank.

| Klasse | Tabelle | Repository |
|---|---|---|
| `Pflegehaushalt` | `t2_pflegehaushalt` | `PflegehaushaltRepository` |
| `Produkt` | `t2_produkt` | `ProduktRepository` |
| `Lieferant` | `t2_lieferant` | `LieferantRepository` |
| `Versorgungsprofil` | `t2_versorgungsprofil` | `VersorgungsprofilRepository` (`profil(haushalt, produkt)`, auch für die Ersatzoption) |
| `Bestand` | `t2_bestand` | `BestandRepository` (`aktuell`, `letzte`) |
| `Bestellung` | `t2_bestellung` | `BestellungRepository` |
| `Lieferung` | `t2_lieferung` | `LieferungRepository` |

Panache im **Repository-Stil** (kein `extends PanacheEntity`). Damit Quarkus die Klassen im JAR findet, erzeugt das
`jandex-maven-plugin` einen Index (`META-INF/jandex.idx`).

```bash
cd code/team2
mvn install -DskipTests      # baut datenmodell zuerst (Reihenfolge in pom.xml)
```

Neue Spalten oder Tabellen nur hier ändern und mit Erion abstimmen.
