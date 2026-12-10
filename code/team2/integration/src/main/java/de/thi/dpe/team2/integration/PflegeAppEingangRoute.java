// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.camel.Exchange;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.spi.IdempotentRepository;
import org.apache.camel.support.processor.idempotent.MemoryIdempotentRepository;

/**
 * T2-12: Nachrichten der Pflege-App an Team 2, nach Stiehls Referenzarchitektur (Deck 07, Folien 35 und 38).
 * Die (simulierte) App schreibt per Postman in eine Queue, Camel liest sie und gibt sie an Team 2 weiter.
 * Queue-Name = Nachrichtenname im BPMN (Schema Sender_Nachricht_Empfänger, Deck 07 Folie 40). Die Route liegt beim
 * Empfänger, also bei Team 2 (Deck 07 Folie 42), neben der Lieferant-Simulation ({@link LieferantRoute}).
 * <ul>
 *   <li>{@code PflegeApp_Kundenentscheidung_Team2}, {@code PflegeApp_Lieferbestaetigung_Team2}: POST /engine-rest/message
 *       an die wartende Empfangen-Aufgabe. Zuordnung über die vorgangId (T2-35), sonst über den Business Key.</li>
 *   <li>{@code PflegeApp_Bestandsmeldung_Team2}: POST /bestand an den Dienst persistenz. Dort wird gespeichert, das
 *       Esper-Ereignis gesendet und der passende Start gewählt (T2-04, T2-05, T2-37). Camel transportiert nur
 *       ("smart endpoints and dumb pipes", Deck 06 Microservices, Folie 15).</li>
 * </ul>
 * Fehler (ungültige Nachricht, keine wartende Instanz, Dienst aus): Die Nachricht landet als Datei in
 * {@code camel-daten/fehler/pflegeapp-….txt}, wie bei der Lieferant-Simulation.
 */
@ApplicationScoped
public class PflegeAppEingangRoute extends RouteBuilder {

    static final String KUNDENENTSCHEIDUNG = "PflegeApp_Kundenentscheidung_Team2";
    static final String LIEFERBESTAETIGUNG = "PflegeApp_Lieferbestaetigung_Team2";
    static final String BESTANDSMELDUNG = "PflegeApp_Bestandsmeldung_Team2";
    static final List<String> ANTWORTEN = List.of(KUNDENENTSCHEIDUNG, LIEFERBESTAETIGUNG);

    /** Pflichtfeld je Antwort mit den erlaubten Werten, genau wie die Bedingungen an den Gateways im BPMN. */
    static final Map<String, String> PFLICHTFELD = Map.of(
            KUNDENENTSCHEIDUNG, "entscheidung",
            LIEFERBESTAETIGUNG, "lieferbefund");
    static final Map<String, Set<String>> ERLAUBT = Map.of(
            KUNDENENTSCHEIDUNG, Set.of("FREIGEBEN", "AENDERN", "ABLEHNEN", "AUFSCHIEBEN"),
            LIEFERBESTAETIGUNG, Set.of("RICHTIG", "TEILWEISE", "FALSCH", "NICHT_GELIEFERT"));

    /** Felder nur für die Zuordnung, sie werden keine Prozessvariablen. */
    private static final Set<String> KOPF = Set.of("businessKey", "vorgangId", "ereignisId");
    private static final ObjectMapper JSON = new ObjectMapper();
    /** T2-25 doppelte Nachrichten erkennen (wie LieferantRoute): schon zugestellte ereignisIds, nur im Speicher. */
    static final IdempotentRepository ZUGESTELLT = MemoryIdempotentRepository.memoryIdempotentRepository(1000);

    @Override
    public void configure() {
        // Ungültige Nachricht, keine wartende Instanz (HTTP 400) oder Dienst aus: ablegen statt verlieren
        onException(Exception.class).handled(true)
                .log("[debug] ✗ Pflege-App: ${exception.message}")
                .to("file:{{team2.camel.ordner}}/fehler?fileName=pflegeapp-${date:now:yyyyMMdd-HHmmss-SSS}.txt")
                .log("[debug] ✗ Nachricht abgelegt in ${header.CamelFileNameProduced}");

        // Kundenentscheidung und Lieferbestätigung -> wartende Empfangen-Aufgabe in der Engine
        for (String queue : ANTWORTEN) {
            from("activemq:queue:" + queue).routeId("t2-" + queue)
                    .log("[debug] Pflege-App: Nachricht aus " + queue + " gelesen: ${body}")
                    .process(e -> {
                        String ein = e.getMessage().getBody(String.class);
                        vorbereiten(e, ein, nachrichtAnEngine(queue, ein));
                    })
                    .filter(PflegeAppEingangRoute::doppelt)
                        .log("[debug] ⚠ Doppelte Nachricht aus " + queue + " (ereignisId ${exchangeProperty.ereignisId}) verworfen")
                        .stop()
                    .end()
                    .log("[debug] POST {{team2.engine.rest-url}}/message ${body}")
                    .to("{{team2.engine.rest-url}}/message")
                    .process(PflegeAppEingangRoute::merken)
                    .log("[debug] ✓ Engine HTTP ${header.CamelHttpResponseCode}: " + queue + " zugestellt");
        }

        // Bestandsmeldung -> Dienst persistenz (speichert, Esper-Ereignis, startet den Vorgang)
        from("activemq:queue:" + BESTANDSMELDUNG).routeId("t2-" + BESTANDSMELDUNG)
                .log("[debug] Pflege-App: Nachricht aus " + BESTANDSMELDUNG + " gelesen: ${body}")
                .process(e -> {
                    String ein = e.getMessage().getBody(String.class);
                    vorbereiten(e, ein, meldungAnPersistenz(ein));
                })
                .filter(PflegeAppEingangRoute::doppelt)
                    .log("[debug] ⚠ Doppelte Bestandsmeldung (ereignisId ${exchangeProperty.ereignisId}) verworfen")
                    .stop()
                .end()
                .log("[debug] POST {{team2.persistenz.rest-url}}/bestand ${body}")
                .to("{{team2.persistenz.rest-url}}/bestand")
                .process(PflegeAppEingangRoute::merken)
                .log("[debug] ✓ persistenz HTTP ${header.CamelHttpResponseCode}: ${body}");
    }

    /** ereignisId der eingehenden Nachricht merken, HTTP-POST mit JSON vorbereiten, neuen Body setzen. */
    private static void vorbereiten(Exchange e, String eingang, String ausgang) {
        e.setProperty("ereignisId", ereignisId(eingang));
        e.getMessage().setHeader(Exchange.HTTP_METHOD, "POST");
        e.getMessage().setHeader(Exchange.CONTENT_TYPE, "application/json");
        e.getMessage().setBody(ausgang);
    }

    /**
     * Body für POST /message wie auf der Folie (Deck 08a, Folie 6): messageName, processVariables mit Typ und
     * resultEnabled. Zugeordnet wird über die vorgangId als Korrelationsschlüssel; fehlt sie, über den Business Key.
     * Das Pflichtfeld (entscheidung bzw. lieferbefund) wird vorher geprüft, damit kein ungültiger Wert am Gateway
     * ankommt.
     */
    static String nachrichtAnEngine(String messageName, String appJson) throws Exception {
        JsonNode ein = JSON.readTree(appJson);
        String feld = PFLICHTFELD.get(messageName);
        String wert = text(ein, feld);
        if (wert == null || !ERLAUBT.get(messageName).contains(wert)) {
            throw new IllegalArgumentException(feld + " fehlt oder ist ungültig (erlaubt: "
                    + ERLAUBT.get(messageName) + "): " + appJson);
        }
        ObjectNode aus = JSON.createObjectNode();
        aus.put("messageName", messageName);
        String vorgangId = text(ein, "vorgangId");
        String businessKey = text(ein, "businessKey");
        if (vorgangId != null) {
            ObjectNode schluessel = aus.putObject("correlationKeys").putObject("vorgangId");
            schluessel.put("value", vorgangId);
            schluessel.put("type", "String");
        } else if (businessKey != null) {
            aus.put("businessKey", businessKey);
        } else {
            throw new IllegalArgumentException("vorgangId oder businessKey fehlt: " + appJson);
        }
        ObjectNode variablen = aus.putObject("processVariables");
        ein.fields().forEachRemaining(f -> {
            JsonNode w = f.getValue();
            if (!KOPF.contains(f.getKey()) && !w.isNull()) {
                String typ = w.isBoolean() ? "Boolean" : w.isIntegralNumber() ? "Long" : w.isNumber() ? "Double" : "String";
                ObjectNode v = variablen.putObject(f.getKey());
                v.set("value", w.isValueNode() ? w : JSON.valueToTree(w.toString()));
                v.put("type", typ);
            }
        });
        aus.put("resultEnabled", true);
        return aus.toString();
    }

    /** Body für POST /bestand (persistenz): pflegehaushaltId, produktId und menge der App-Meldung, sonst nichts. */
    static String meldungAnPersistenz(String appJson) throws Exception {
        JsonNode ein = JSON.readTree(appJson);
        for (String feld : List.of("pflegehaushaltId", "produktId", "menge")) {
            if (!ein.hasNonNull(feld)) {
                throw new IllegalArgumentException("Bestandsmeldung ohne " + feld + ": " + appJson);
            }
        }
        if (!ein.get("menge").isIntegralNumber()) {
            throw new IllegalArgumentException("menge muss eine ganze Zahl sein: " + appJson);
        }
        ObjectNode aus = JSON.createObjectNode();
        aus.put("pflegehaushaltId", ein.get("pflegehaushaltId").asText());
        aus.put("produktId", ein.get("produktId").asText());
        aus.put("menge", ein.get("menge").asInt());
        return aus.toString();
    }

    /** ereignisId der Nachricht (Ereignisrahmen, Integrationspaket 6.5) oder null. */
    static String ereignisId(String json) {
        try {
            JsonNode id = JSON.readTree(json).get("ereignisId");
            return id == null || id.isNull() ? null : id.asText();
        } catch (Exception e) {
            return null;
        }
    }

    /** Nachricht mit dieser ereignisId wurde schon zugestellt. Ohne ereignisId wird nichts erkannt. */
    static boolean doppelt(Exchange e) {
        String id = e.getProperty("ereignisId", String.class);
        return id != null && ZUGESTELLT.contains(id);
    }

    /** Erst nach erfolgreicher Zustellung merken, damit eine abgelegte Nachricht erneut geschickt werden kann. */
    static void merken(Exchange e) {
        String id = e.getProperty("ereignisId", String.class);
        if (id != null) {
            ZUGESTELLT.add(id);
        }
    }

    private static String text(JsonNode n, String feld) {
        JsonNode w = n.get(feld);
        return w == null || w.isNull() || w.asText().isBlank() ? null : w.asText();
    }
}
