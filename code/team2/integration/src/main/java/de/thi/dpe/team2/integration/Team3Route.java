// Verantwortlich: Amar
package de.thi.dpe.team2.integration;

import jakarta.enterprise.context.ApplicationScoped;
import org.apache.camel.Exchange;
import org.apache.camel.builder.RouteBuilder;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * T2-17 Team 3 (Kommunikation, Fristen, Nachfassen). Stiehl: erst die eigenen Prozesse durchlaufen lassen,
 * die anderen Teams selbst simulieren.
 * <p>
 * Hin: "Nachfassen beauftragen" und "Klärung beauftragen" schreiben per HTTP-Konnektor in die Queues
 * Team2_Team3_Nachfassauftrag / Team2_Team3_Klaerungsauftrag (Deck 09 Folie 19-21, Deck 07 Fall 2).
 * Der STUB liest sie, solange Team 3 es noch nicht selbst tut, und legt jeden Auftrag als JSON-Datei ab.
 * Austauschbar (Teamauftrag 2, Kap. 7.1): Liest Team 3 die Queues selbst, wird nur der Stub abgeschaltet
 * (team2.team3-simulation.aktiv=false), am Prozess ändert sich nichts.
 * <p>
 * Zurück: Das Klärungsergebnis schickt Team 3 (oder wir per Postman) in die Queue Team3_Klaerungsergebnis_Team2.
 * Camel stellt es per POST /message an die wartende Instanz zu, genau wie beim Lieferanten (T2-16, Deck 10 Folie 38).
 * Diese Richtung bleibt auch mit dem echten Team 3 bestehen.
 */
@ApplicationScoped
public class Team3Route extends RouteBuilder {

    static final String[] AUFTRAEGE = {"Team2_Team3_Nachfassauftrag", "Team2_Team3_Klaerungsauftrag"};
    static final String ERGEBNIS = "Team3_Klaerungsergebnis_Team2";

    @ConfigProperty(name = "team2.team3-simulation.aktiv")
    boolean simulation;
    @ConfigProperty(name = "team2.camel.ordner")
    String ordner;

    @Override
    public void configure() {
        onException(Exception.class).handled(true)
                .log("[debug] ✗ Team 3: ${exception.message}")
                .to("file:" + ordner + "/fehler?fileName=team3-${date:now:yyyyMMdd-HHmmss-SSS}.txt")
                .log("[debug] ✗ Nachricht abgelegt in ${header.CamelFileNameProduced}");

        if (simulation) {
            for (String queue : AUFTRAEGE) {
                from("activemq:queue:" + queue).routeId("t2-team3-simulation-" + queue)
                        .log("[debug] SIMULATION Team 3: Auftrag aus " + queue + " erhalten: ${body}")
                        .to("file:" + ordner + "/team3-simulation?fileName=" + queue + "-${date:now:yyyyMMdd-HHmmss-SSS}.json")
                        .log("[debug] SIMULATION Team 3: abgelegt in ${header.CamelFileNameProduced}. "
                                + "Antwort (nur bei Klärung) per Postman: Ordner 6 Team 3 antwortet");
            }
        }

        from("activemq:queue:" + ERGEBNIS).routeId("t2-" + ERGEBNIS)
                .log("[debug] Team 3: Nachricht aus " + ERGEBNIS + " gelesen: ${body}")
                .process(e -> {
                    String body = e.getMessage().getBody(String.class);
                    e.setProperty("ereignisId", LieferantRoute.ereignisId(body));
                    e.getMessage().setHeader(Exchange.HTTP_METHOD, "POST");
                    e.getMessage().setHeader(Exchange.CONTENT_TYPE, "application/json");
                    e.getMessage().setBody(LieferantRoute.nachricht(ERGEBNIS, body));
                })
                // T2-25: doppelte Nachrichten über ereignisId erkennen, wie beim Lieferanten
                .filter(LieferantRoute::doppelt)
                    .log("[debug] ⚠ Doppelte Nachricht aus " + ERGEBNIS + " (ereignisId ${exchangeProperty.ereignisId}) verworfen")
                    .stop()
                .end()
                .log("[debug] POST {{team2.engine.rest-url}}/message ${body}")
                .to("{{team2.engine.rest-url}}/message")
                .process(LieferantRoute::merken)
                .log("[debug] ✓ Engine HTTP ${header.CamelHttpResponseCode}: " + ERGEBNIS + " zugestellt");
    }
}
