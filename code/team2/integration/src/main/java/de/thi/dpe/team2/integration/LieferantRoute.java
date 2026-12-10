// Verantwortlich: Amar
package de.thi.dpe.team2.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Map;
import org.apache.camel.Exchange;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.spi.IdempotentRepository;
import org.apache.camel.support.processor.idempotent.MemoryIdempotentRepository;

/**
 * T2-16 Lieferant-Simulation, aufgebaut wie Stiehl Deck 10, Folie 38 und Projektvorgaben (Pflichtpunkte 4 und 5):
 * Der (simulierte) Lieferant schreibt seine Nachricht per Postman in eine Queue (ActiveMQ-REST-API). Camel liest sie,
 * baut daraus den Body für die Nachrichtenkorrelation und schickt ihn per POST an /engine-rest/message.
 * Die wartende Empfangen-Aufgabe läuft dann weiter (Zuordnung über den Business Key).
 * <p>
 * Queue-Name = Nachrichtenname im BPMN (Schema Sender_Nachricht_Empfänger, Deck 07 Folie 40-42).
 * LF-0001 spricht XML (wie in T2-15): Kommt XML, wandelt Camel es vorher in JSON um.
 */
@ApplicationScoped
public class LieferantRoute extends RouteBuilder {

    static final List<String> QUEUES = List.of("Lieferant_Bestellantwort_Team2", "Lieferant_Versandmeldung_Team2");
    /** Die ganze Nachricht landet zusätzlich in einer Variable: Bestellabwicklung gibt `bestellung`, Lieferprüfung `lieferung`
     *  nach oben (out-Mapping im BPMN), Lieferbestätigung und Liefernachweis an Team 1 schicken sie mit. */
    static final Map<String, String> GESAMT = Map.of(
            "Lieferant_Bestellantwort_Team2", "bestellung", "Lieferant_Versandmeldung_Team2", "lieferung");
    private static final ObjectMapper JSON = new ObjectMapper();
    /** T2-25 doppelte Nachrichten erkennen (Idempotent Receiver): schon zugestellte ereignisIds. Erst nach erfolgreicher
     *  Zustellung gemerkt, damit eine abgelegte Nachricht (Ordner fehler) erneut geschickt werden kann. */
    // shortcut: nur im Speicher (letzte 1000), nach Neustart von integration vergessen; dauerhaft wäre ein JDBC-Repository
    static final IdempotentRepository ZUGESTELLT = MemoryIdempotentRepository.memoryIdempotentRepository(1000);

    @Override
    public void configure() {
        // Nachricht passt zu keiner wartenden Instanz (HTTP 400) oder Engine aus: ablegen statt verlieren
        onException(Exception.class).handled(true)
                .log("[debug] ✗ Lieferant: ${exception.message}")
                .to("file:{{team2.camel.ordner}}/fehler?fileName=lieferant-${date:now:yyyyMMdd-HHmmss-SSS}.txt")
                .log("[debug] ✗ Nachricht abgelegt in ${header.CamelFileNameProduced}");

        for (String queue : QUEUES) {
            from("activemq:queue:" + queue).routeId("t2-" + queue)
                    .log("[debug] Lieferant: Nachricht aus " + queue + " gelesen: ${body}")
                    .process(e -> {
                        String body = e.getMessage().getBody(String.class).trim();
                        if (body.startsWith("<")) {
                            body = XmlJson.xmlZuJson(body);
                        }
                        e.setProperty("ereignisId", ereignisId(body));
                        e.getMessage().setHeader(Exchange.HTTP_METHOD, "POST");
                        e.getMessage().setHeader(Exchange.CONTENT_TYPE, "application/json");
                        e.getMessage().setBody(nachricht(queue, body));
                    })
                    .filter(LieferantRoute::doppelt)
                        .log("[debug] ⚠ Doppelte Nachricht aus " + queue + " (ereignisId ${exchangeProperty.ereignisId}) verworfen")
                        .stop()
                    .end()
                    .log("[debug] POST {{team2.engine.rest-url}}/message ${body}")
                    .to("{{team2.engine.rest-url}}/message")
                    .process(LieferantRoute::merken)
                    .log("[debug] ✓ Engine HTTP ${header.CamelHttpResponseCode}: " + queue + " zugestellt");
        }
    }

    /** ereignisId der Nachricht (Ereignisrahmen 6.5) oder null, wenn der Absender keine mitschickt. */
    static String ereignisId(String json) throws Exception {
        JsonNode id = JSON.readTree(json).get("ereignisId");
        return id == null || id.isNull() ? null : id.asText();
    }

    /** Nachricht mit dieser ereignisId wurde schon zugestellt. Ohne ereignisId wird nichts erkannt. */
    static boolean doppelt(Exchange e) {
        String id = e.getProperty("ereignisId", String.class);
        return id != null && ZUGESTELLT.contains(id);
    }

    static void merken(Exchange e) {
        String id = e.getProperty("ereignisId", String.class);
        if (id != null) {
            ZUGESTELLT.add(id);
        }
    }

    /**
     * Body für POST /message wie auf der Folie: messageName, businessKey, processVariables (mit Typ), resultEnabled.
     * Alle Felder außer businessKey werden Prozessvariablen, dazu die ganze Nachricht als JSON-Text in `bestellung`/`lieferung`.
     */
    static String nachricht(String messageName, String lieferantJson) throws Exception {
        JsonNode ein = JSON.readTree(lieferantJson);
        if (!ein.hasNonNull("businessKey")) {
            throw new IllegalArgumentException("businessKey fehlt: " + lieferantJson);
        }
        ObjectNode aus = JSON.createObjectNode();
        aus.put("messageName", messageName);
        aus.put("businessKey", ein.get("businessKey").asText());
        ObjectNode variablen = aus.putObject("processVariables");
        ein.fields().forEachRemaining(f -> {
            if (!f.getKey().equals("businessKey")) {
                JsonNode w = f.getValue();
                String typ = w.isBoolean() ? "Boolean" : w.isIntegralNumber() ? "Long" : w.isNumber() ? "Double" : "String";
                ObjectNode v = variablen.putObject(f.getKey());
                v.set("value", w.isValueNode() ? w : JSON.valueToTree(w.toString()));
                v.put("type", typ);
            }
        });
        if (GESAMT.containsKey(messageName)) {
            ObjectNode gesamt = ein.deepCopy();
            gesamt.remove("businessKey");
            variablen.putObject(GESAMT.get(messageName)).put("value", gesamt.toString()).put("type", "String");
        }
        aus.put("resultEnabled", true);
        return aus.toString();
    }
}
