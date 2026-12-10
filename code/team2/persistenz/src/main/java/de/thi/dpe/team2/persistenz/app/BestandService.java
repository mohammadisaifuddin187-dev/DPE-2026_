// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.persistenz.app;

import de.thi.dpe.team2.datenmodell.Bestand;
import de.thi.dpe.team2.datenmodell.BestandRepository;
import de.thi.dpe.team2.datenmodell.Versorgungsprofil;
import de.thi.dpe.team2.datenmodell.VersorgungsprofilRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

/** Fachlogik rund um den Bestand (T2-03, T2-04). Team 2 ist führendes System für den Ist-Bestand. */
@ApplicationScoped
public class BestandService {

    @Inject
    BestandRepository bestaende;

    @Inject
    VersorgungsprofilRepository profile;

    /**
     * Ergebnis einer gespeicherten Meldung. {@code produktId} ist das Produkt des Versorgungsprofils (auch wenn die App
     * die Ersatzoption gemeldet hat). Den Mindestbestand braucht der Prozessstart, Zeitpunkt und Verbrauchsannahme das
     * Bestandsereignis für Esper (T2-37).
     */
    public record Gespeichert(Long bestandId, String produktId, int menge, int mindestbestand, LocalDateTime zeitpunkt,
                              BigDecimal verbrauchProTag) {
    }

    /**
     * Speichert eine Bestandsmeldung aus der Pflege-App als neuen Eintrag.
     * Die Transaktion endet mit dieser Methode, damit die Worker den neuen Bestand sofort lesen können.
     * <p>
     * Meldet die App die hinterlegte Ersatzoption, zählt der Bestand zum Versorgungsprofil und wird unter dessen
     * Produkt gespeichert. So rechnet auch prozesslogik (Reichweite, Fortschreibung), und der Business Key bleibt
     * derselbe, damit "Laufenden Vorgang prüfen" keinen zweiten Vorgang zulässt.
     */
    @Transactional
    public Gespeichert meldungSpeichern(String pflegehaushaltId, String produktId, int menge) {
        if (menge < 0) {
            throw new BadRequestException("Die Menge darf nicht negativ sein.");
        }
        Versorgungsprofil profil = profile.profil(pflegehaushaltId, produktId)
                .orElseThrow(() -> new NotFoundException(
                        "Kein Versorgungsprofil für Haushalt " + pflegehaushaltId + " und Produkt " + produktId));

        Bestand b = new Bestand();
        b.pflegehaushaltId = pflegehaushaltId;
        b.produktId = profil.produktId;
        b.menge = menge;
        b.zeitpunkt = LocalDateTime.now();
        b.herkunft = Bestand.HERKUNFT_APP;
        bestaende.persist(b);

        return new Gespeichert(b.id, profil.produktId, menge, profil.mindestbestand, b.zeitpunkt,
                profil.verbrauchProTag);
    }

    /** Aktueller Ist-Bestand; mit der Ersatzoption abgefragt gilt das Produkt des Versorgungsprofils. */
    public Optional<Bestand> aktuell(String pflegehaushaltId, String produktId) {
        String produkt = profile.profil(pflegehaushaltId, produktId).map(p -> p.produktId).orElse(produktId);
        return bestaende.aktuell(pflegehaushaltId, produkt);
    }
}
