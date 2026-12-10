// Verantwortlich: Saifudin Mohammadi
package de.thi.dpe.team2.prozesslogik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.thi.dpe.team2.prozesslogik.daten.Versorgungsprofil;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Story T2-30: jedes Versorgungsprofil bekommt alle pruefintervallTage einen eigenen Prüftermin. */
class PrueftermineTest {

    static Versorgungsprofil profil(String haushalt, String produkt, int intervall) {
        Versorgungsprofil p = new Versorgungsprofil();
        p.pflegehaushaltId = haushalt;
        p.produktId = produkt;
        p.pruefintervallTage = intervall;
        return p;
    }

    @Test
    void alleZehnTageGenauEinmal() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        int treffer = 0;
        for (int i = 0; i < 30; i++) {
            if (Prueftermine.faellig(10, start.plusDays(i))) {
                treffer++;
            }
        }
        assertEquals(3, treffer);
    }

    @Test
    void einEigenerKeyJeProfil() {
        LocalDate tag = LocalDate.ofEpochDay(20 * 1000);   // durch 10 und 5 teilbar, nicht durch 7
        var keys = Prueftermine.faelligeVorgaenge(List.of(
                profil("PH-0002", "TP-L", 5), profil("PH-0001", "TP-M", 10), profil("PH-0001", "TP-S", 7)), tag);
        assertEquals(List.of("PH-0001:TP-M", "PH-0002:TP-L"), keys);
    }

    @Test
    void naechsterTagNichtFaellig() {
        LocalDate tag = LocalDate.ofEpochDay(20 * 1000);
        assertTrue(Prueftermine.faellig(10, tag));
        assertFalse(Prueftermine.faellig(10, tag.plusDays(1)));
    }

    @Test
    void intervallNullIstDatenfehler() {
        assertThrows(IllegalStateException.class, () -> Prueftermine.faellig(0, LocalDate.now()));
    }
}
