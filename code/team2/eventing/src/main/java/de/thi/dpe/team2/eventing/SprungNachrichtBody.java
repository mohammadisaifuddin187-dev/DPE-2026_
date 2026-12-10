// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;

/** Baut den Body für POST /engine-rest/message aus den JMS-Properties (Deck 10 Folie 38: StartTempAlertProcessBody). */
public class SprungNachrichtBody implements Processor {

    private final ObjectMapper json = new ObjectMapper();
    private final String nachricht;

    public SprungNachrichtBody(String nachricht) {
        this.nachricht = nachricht;
    }

    @Override
    public void process(Exchange exchange) throws Exception {
        var in = exchange.getIn();
        String haushalt = in.getHeader("pflegehaushaltId", String.class);
        String produkt = in.getHeader("produktId", String.class);
        Double beobachtet = in.getHeader("beobachtetProTag", Double.class);
        Double annahme = in.getHeader("annahmeProTag", Double.class);
        if (haushalt == null || produkt == null || beobachtet == null || annahme == null) {
            throw new IllegalArgumentException("Verbrauchssprung ohne pflegehaushaltId, produktId, beobachtetProTag oder annahmeProTag");
        }

        ObjectNode body = json.createObjectNode();
        body.put("messageName", nachricht);
        // T2-18: startet den eigenen Prozess T2_Verbrauchssprung (Deck 10 Folie 39), nicht den
        // Hauptprozess (T2-004). Business Key wie im Rest von Team 2; "Laufenden Vorgang prüfen" zählt nur den Hauptprozess.
        body.put("businessKey", haushalt + ":" + produkt);
        ObjectNode variablen = body.putObject("processVariables");
        variablen.putObject("pflegehaushaltId").put("value", haushalt).put("type", "String");
        variablen.putObject("produktId").put("value", produkt).put("type", "String");
        variablen.putObject("beobachteterVerbrauchProTag").put("value", beobachtet).put("type", "Double");
        variablen.putObject("annahmeProTag").put("value", annahme).put("type", "Double");
        body.put("resultEnabled", true);

        in.removeHeaders("*");
        in.setHeader(Exchange.HTTP_METHOD, "POST");
        in.setHeader(Exchange.CONTENT_TYPE, "application/json");
        in.setBody(json.writeValueAsString(body));
    }
}
