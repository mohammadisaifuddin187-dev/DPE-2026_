// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

/** Ereignis: gemeldeter Bestand eines Produkts in einem Haushalt (wie TemperatureEvent, Deck 10 Folie 32). */
public class BestandEvent {

    private final String pflegehaushaltId;
    private final String produktId;
    private final int menge;
    private final long zeitpunktMs;
    private final double verbrauchProTag;

    /**
     * @param menge           Ist-Bestand in Stück
     * @param zeitpunktMs     Zeitpunkt der Meldung in Millisekunden
     * @param verbrauchProTag Verbrauchsannahme aus dem Versorgungsprofil
     */
    public BestandEvent(String pflegehaushaltId, String produktId, int menge, long zeitpunktMs,
                        double verbrauchProTag) {
        this.pflegehaushaltId = pflegehaushaltId;
        this.produktId = produktId;
        this.menge = menge;
        this.zeitpunktMs = zeitpunktMs;
        this.verbrauchProTag = verbrauchProTag;
    }

    public String getPflegehaushaltId() {
        return pflegehaushaltId;
    }

    public String getProduktId() {
        return produktId;
    }

    public int getMenge() {
        return menge;
    }

    public long getZeitpunktMs() {
        return zeitpunktMs;
    }

    public double getVerbrauchProTag() {
        return verbrauchProTag;
    }
}
