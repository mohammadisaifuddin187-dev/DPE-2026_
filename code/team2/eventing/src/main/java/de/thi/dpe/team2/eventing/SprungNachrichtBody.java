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
        if (haushalt == null || produkt == null || beobachtet == null) {
            throw new IllegalArgumentException("Verbrauchssprung ohne pflegehaushaltId, produktId oder beobachtetProTag");
        }

        ObjectNode body = json.createObjectNode();
        body.put("messageName", nachricht);
        // Korrelation wie im Rest von Team 2 über den Business Key
        body.put("businessKey", haushalt + ":" + produkt);
        ObjectNode variablen = body.putObject("processVariables");
        variablen.putObject("verbrauchssprung").put("value", true).put("type", "Boolean");
        variablen.putObject("beobachteterVerbrauchProTag").put("value", beobachtet).put("type", "Double");
        body.put("resultEnabled", true);

        in.removeHeaders("*");
        in.setHeader(Exchange.HTTP_METHOD, "POST");
        in.setHeader(Exchange.CONTENT_TYPE, "application/json");
        in.setBody(json.writeValueAsString(body));
    }
}
