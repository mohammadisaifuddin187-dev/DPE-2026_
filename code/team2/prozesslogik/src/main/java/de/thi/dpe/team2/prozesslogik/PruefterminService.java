// Verantwortlich: Saifudin Mohammadi
package de.thi.dpe.team2.prozesslogik;

import de.thi.dpe.team2.datenmodell.VersorgungsprofilRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Service-Aufgabe "Fällige Prüftermine ermitteln" im Prozess T2_Pruefterminplanung (Story T2-30). */
@ApplicationScoped
public class PruefterminService {

    @Inject
    VersorgungsprofilRepository profile;

    /**
     * Antwort: faelligeVorgaenge = Liste der Business Keys, anzahlFaellig = Anzahl.
     * Optional "stichtag" (yyyy-MM-dd) zum Testen, sonst heute.
     */
    @Transactional
    public Map<String, Object> ermitteln(Map<String, Object> v) {
        Object stichtag = v.get("stichtag");
        LocalDate tag = stichtag == null ? LocalDate.now() : LocalDate.parse(stichtag.toString());
        List<String> keys = Prueftermine.faelligeVorgaenge(profile.listAll(), tag);
        return Map.of("faelligeVorgaenge", keys, "anzahlFaellig", keys.size());
    }
}
