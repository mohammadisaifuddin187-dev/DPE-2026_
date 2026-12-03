// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Testprodukt M: Annahme 4 Stück/Tag, Sprung also ab 6 Stück/Tag. */
class SprungErkennungTest {

    private final List<VerbrauchssprungSubscriber.Sprung> spruenge = new ArrayList<>();
    private final SprungErkennung esper = new SprungErkennung(new VerbrauchssprungSubscriber(spruenge::add));

    @AfterEach
    void ende() {
        esper.close();
    }

    private void bestand(double tag, int menge) {
        bestand("PH-0001", tag, menge);
    }

    private void bestand(String haushalt, double tag, int menge) {
        esper.sendEvent(new BestandEvent(haushalt, "TP-M", menge, 1_800_000_000_000L + (long) (tag * 86_400_000L), 4));
    }

    @Test
    void normalerVerbrauchIstKeinSprung() {
        bestand(0, 120);
        bestand(1, 116);
        bestand(2, 112);
        assertEquals(0, spruenge.size());
    }

    @Test
    void dreifacherVerbrauchIstEinSprung() { // TF10: 4 -> 12 Stück/Tag
        bestand(0, 120);
        bestand(1, 108);
        assertEquals(1, spruenge.size());
        assertEquals("PH-0001", spruenge.get(0).pflegehaushaltId());
        assertEquals(12.0, spruenge.get(0).beobachtetProTag(), 0.001);
    }

    @Test
    void grenzeGenauUndKnappDarunter() {
        bestand("A", 0, 120);
        bestand("A", 1, 114); // 6 = genau Faktor 1,5
        bestand("B", 0, 120);
        bestand("B", 1, 115); // 5
        assertEquals(1, spruenge.size());
        assertEquals("A", spruenge.get(0).pflegehaushaltId());
    }

    @Test
    void wenigerAlsEinTagReichtNicht() {
        bestand(0, 120);
        bestand(0.5, 100);
        assertEquals(0, spruenge.size());
    }

    @Test
    void kleineMeldungenWerdenZusammengezaehlt() {
        bestand(0, 120);
        bestand(0.5, 114);
        bestand(1, 108);
        assertEquals(1, spruenge.size());
    }

    @Test
    void lieferungZaehltNichtAlsVerbrauch() {
        bestand(0, 30);
        bestand(1, 120);
        bestand(2, 116);
        assertEquals(0, spruenge.size());
    }

    @Test
    void haushalteWerdenGetrenntAusgewertet() {
        bestand("A", 0, 120);
        bestand("B", 1, 60);
        bestand("A", 1, 116);
        bestand("B", 2, 56);
        assertEquals(0, spruenge.size());
    }

    @Test
    void sprungNachNormalenTagenWirdErkannt() {
        bestand(0, 120);
        bestand(1, 116);
        bestand(2, 112);
        bestand(3, 100); // 12 an einem Tag
        assertEquals(1, spruenge.size());
    }

    @Test
    void gemeldeteEreignisseZaehlenNichtDoppelt() {
        bestand(0, 200);
        bestand(1, 188); // Sprung
        bestand(2, 176); // neuer Anfang, noch kein zweiter Sprung
        assertEquals(1, spruenge.size());
        bestand(3, 164); // der hohe Verbrauch hält an
        assertEquals(2, spruenge.size());
    }

    @Test
    void mehrAlsSiebenTageZurueckZaehltNicht() {
        bestand(0, 200);
        bestand(8, 100);
        assertEquals(0, spruenge.size());
    }
}
