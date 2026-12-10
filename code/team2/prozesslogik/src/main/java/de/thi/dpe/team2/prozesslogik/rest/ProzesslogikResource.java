// Verantwortlich: Saifudin Mohammadi (übernommen von Mohammed)
package de.thi.dpe.team2.prozesslogik.rest;

import de.thi.dpe.team2.prozesslogik.ProzesslogikService;
import de.thi.dpe.team2.prozesslogik.PruefterminService;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.Map;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

/**
 * REST-Dienst der Prozesslogik. Die Service-Aufgaben im BPMN rufen ihn direkt über den HTTP-Konnektor auf
 * (Stiehl 07 Folie 36 "Fall 1", 06 Folien 52-60): Service-Aufgabe -> REST-Webservice -> Geschäftslogik -> JPA -> DB.
 * <p>
 * Jeder Aufruf bekommt die benötigten Prozessvariablen als JSON und antwortet mit den neuen Variablen als JSON.
 * Das Skript t2_antwort_uebernehmen.js setzt sie danach im Prozess.
 * <ul>
 *   <li>POST /prozesslogik/vorgang-pruefen      (Hauptprozess, "Laufenden Vorgang prüfen")</li>
 *   <li>POST /prozesslogik/reichweite-berechnen (Hauptprozess, "Verbrauch und Reichweite berechnen")</li>
 *   <li>POST /prozesslogik/vorschlag-erstellen  (Bestellfreigabe, "Produkt und Menge vorschlagen")</li>
 *   <li>POST /prozesslogik/ersatzoption-pruefen (Bestellabwicklung, "Ersatzoption prüfen")</li>
 *   <li>POST /prozesslogik/bestand-fortschreiben (Hauptprozess, "Bestand und Verbrauch fortschreiben")</li>
 *   <li>POST /prozesslogik/prueftermine-ermitteln (Prüfterminplanung, "Fällige Prüftermine ermitteln", T2-30)</li>
 * </ul>
 * Testen ohne Engine, z. B. mit Postman: POST http://localhost:8092/prozesslogik/reichweite-berechnen
 * mit {"businessKey":"PH-0001:TP-M"}.
 */
@Path("/prozesslogik")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class ProzesslogikResource {

    private static final Logger LOG = Logger.getLogger(ProzesslogikResource.class);

    @Inject
    ProzesslogikService service;

    // Verantwortlich: Saifudin Mohammadi (T2-30)
    @Inject
    PruefterminService prueftermine;

    @POST
    @Path("/vorgang-pruefen")
    public Map<String, Object> vorgangPruefen(Map<String, Object> variablen) {
        return protokoll("vorgang-pruefen", variablen, service.vorgangPruefen(variablen));
    }

    @POST
    @Path("/reichweite-berechnen")
    public Map<String, Object> reichweiteBerechnen(Map<String, Object> variablen) {
        return protokoll("reichweite-berechnen", variablen, service.reichweiteBerechnen(variablen));
    }

    @POST
    @Path("/vorschlag-erstellen")
    public Map<String, Object> vorschlagErstellen(Map<String, Object> variablen) {
        return protokoll("vorschlag-erstellen", variablen, service.vorschlagErstellen(variablen));
    }

    @POST
    @Path("/ersatzoption-pruefen")
    public Map<String, Object> ersatzoptionPruefen(Map<String, Object> variablen) {
        return protokoll("ersatzoption-pruefen", variablen, service.ersatzoptionPruefen(variablen));
    }

    @POST
    @Path("/bestand-fortschreiben")
    public Map<String, Object> bestandFortschreiben(Map<String, Object> variablen) {
        return protokoll("bestand-fortschreiben", variablen, service.bestandFortschreiben(variablen));
    }

    // Verantwortlich: Saifudin Mohammadi (T2-30)
    @POST
    @Path("/prueftermine-ermitteln")
    public Map<String, Object> prueftermineErmitteln(Map<String, Object> variablen) {
        return protokoll("prueftermine-ermitteln", variablen, prueftermine.ermitteln(variablen));
    }

    private static Map<String, Object> protokoll(String aufgabe, Map<String, Object> ein, Map<String, Object> aus) {
        LOG.infof("%s (%s): %s", aufgabe, ein.get("businessKey"), aus);
        return aus;
    }

    /** Fehlende oder falsche Eingaben: 400. Der Prozess wiederholt die Aufgabe und meldet danach einen Incident. */
    @ServerExceptionMapper
    public RestResponse<Map<String, Object>> eingabeFehler(IllegalArgumentException e) {
        LOG.warnf("Eingabe fehlerhaft: %s", e.getMessage());
        return RestResponse.status(Response.Status.BAD_REQUEST, Map.of("fehler", String.valueOf(e.getMessage())));
    }

    /** Fehlende Daten (z. B. kein Versorgungsprofil) oder Engine nicht erreichbar: 500. */
    @ServerExceptionMapper
    public RestResponse<Map<String, Object>> datenFehler(IllegalStateException e) {
        LOG.errorf("Verarbeitung fehlgeschlagen: %s", e.getMessage());
        return RestResponse.status(Response.Status.INTERNAL_SERVER_ERROR, Map.of("fehler", String.valueOf(e.getMessage())));
    }
}
