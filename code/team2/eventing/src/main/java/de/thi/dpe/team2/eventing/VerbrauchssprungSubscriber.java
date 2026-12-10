// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

import java.util.Map;
import java.util.function.Consumer;

/** Regel und Reaktion in einer Klasse, wie CriticalEventSubscriber (Deck 10 Folie 34-36). */
public class VerbrauchssprungSubscriber {

    /** Ab diesem Faktor gegenüber der Annahme ist es ein Sprung (Projektannahme, wie Rechner.SPRUNG_FAKTOR). */
    private static final String SPRUNG_FAKTOR = "1.5";
    /** Mindestens 1 Tag beobachten (wie Rechner.verbrauchssprung), höchstens 7 Tage zurück (Projektannahme). */
    private static final String MIN_TAGE = "1.0";
    private static final String MAX_TAGE = "7.0";
    private static final String MS_PRO_TAG = "86400000.0";

    /** Erkannter Sprung. */
    public record Sprung(String pflegehaushaltId, String produktId, double beobachtetProTag, double annahmeProTag) {
    }

    private final Consumer<Sprung> ziel;

    public VerbrauchssprungSubscriber(Consumer<Sprung> ziel) {
        this.ziel = ziel;
    }

    /**
     * A = Anfang, B = beliebig viele Meldungen dazwischen, C = Meldung, bei der der Verbrauch seit A zu hoch ist.
     * Der Bestand darf nie steigen (sonst war es eine Lieferung). partition by trennt Haushalte und Produkte.
     */
    public String getStatement() {
        String tageBisB = "(B.zeitpunktMs - A.zeitpunktMs) / " + MS_PRO_TAG;
        String tageBisC = "(C.zeitpunktMs - A.zeitpunktMs) / " + MS_PRO_TAG;
        return "select * from BestandEvent "
                + "match_recognize ( "
                + "  partition by pflegehaushaltId, produktId "
                + "  measures A as anfang, C as ende "
                + "  pattern (A B* C) "
                + "  define "
                + "    B as B.menge <= prev(B.menge, 1) and " + tageBisB + " <= " + MAX_TAGE + ", "
                + "    C as C.menge <= prev(C.menge, 1) and C.verbrauchProTag > 0 "
                + "      and " + tageBisC + " >= " + MIN_TAGE + " and " + tageBisC + " <= " + MAX_TAGE
                + "      and (A.menge - C.menge) >= " + SPRUNG_FAKTOR + " * C.verbrauchProTag * " + tageBisC
                + ")";
    }

    /** Wird von Esper aufgerufen, sobald das Muster erkannt wurde. */
    public void update(Map<String, BestandEvent> ereignisse) {
        BestandEvent anfang = ereignisse.get("anfang");
        BestandEvent ende = ereignisse.get("ende");
        double tage = (ende.getZeitpunktMs() - anfang.getZeitpunktMs()) / Double.parseDouble(MS_PRO_TAG);
        ziel.accept(new Sprung(ende.getPflegehaushaltId(), ende.getProduktId(),
                (anfang.getMenge() - ende.getMenge()) / tage, ende.getVerbrauchProTag()));
    }
}
