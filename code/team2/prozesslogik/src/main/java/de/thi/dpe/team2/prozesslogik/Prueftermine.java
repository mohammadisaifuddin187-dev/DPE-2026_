// Verantwortlich: Saifudin Mohammadi
package de.thi.dpe.team2.prozesslogik;

import de.thi.dpe.team2.prozesslogik.daten.Versorgungsprofil;
import java.time.LocalDate;
import java.util.List;

/**
 * Welche Versorgungsprofile haben heute ihren Prüftermin? (Story T2-30, Schwäche S1)
 * <p>
 * Regel: Ein Profil ist fällig, wenn die Tage seit 01.01.1970 restlos durch sein Prüfintervall teilbar sind.
 * So hat jedes Profil genau alle {@code pruefintervallTage} Tage einen Prüftermin, ohne eigene Spalte
 * "nächste Prüfung" in der Datenbank. Projektannahme, im Team abstimmen (Datenmodell T2-03, Erion).
 */
public final class Prueftermine {

    private Prueftermine() {
    }

    /** true, wenn das Profil am Tag {@code heute} geprüft werden soll. */
    public static boolean faellig(int pruefintervallTage, LocalDate heute) {
        if (pruefintervallTage <= 0) {
            throw new IllegalStateException("Prüfintervall muss größer als 0 sein, ist " + pruefintervallTage);
        }
        return heute.toEpochDay() % pruefintervallTage == 0;
    }

    /** Business Keys PH-<Haushalt>:<Produkt> aller heute fälligen Profile, sortiert. */
    public static List<String> faelligeVorgaenge(List<Versorgungsprofil> profile, LocalDate heute) {
        return profile.stream()
                .filter(p -> faellig(p.pruefintervallTage, heute))
                .map(p -> p.pflegehaushaltId + ":" + p.produktId)
                .sorted()
                .toList();
    }
}
