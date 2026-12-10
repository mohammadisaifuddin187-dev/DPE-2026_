// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.camel.Exchange;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.support.DefaultExchange;
import org.junit.jupiter.api.Test;

/** Body für POST /engine-rest/message (Deck 08a Folie 6): startet T2_Verbrauchssprung mit allen Variablen für die DMN. */
class SprungNachrichtBodyTest {

    private Exchange sprung(Double annahme) {
        Exchange ex = new DefaultExchange(new DefaultCamelContext());
        ex.getIn().setHeader("pflegehaushaltId", "PH-0001");
        ex.getIn().setHeader("produktId", "TP-M");
        ex.getIn().setHeader("beobachtetProTag", 6.0);
        ex.getIn().setHeader("annahmeProTag", annahme);
        return ex;
    }

    @Test
    void bodyEnthaeltNachrichtBusinessKeyUndVariablen() throws Exception {
        Exchange ex = sprung(4.0);
        new SprungNachrichtBody("Esper_Verbrauchssprung_Team2").process(ex);
        JsonNode body = new ObjectMapper().readTree(ex.getIn().getBody(String.class));
        assertEquals("Esper_Verbrauchssprung_Team2", body.get("messageName").asText());
        assertEquals("PH-0001:TP-M", body.get("businessKey").asText());
        JsonNode v = body.get("processVariables");
        assertEquals("PH-0001", v.get("pflegehaushaltId").get("value").asText());
        assertEquals("TP-M", v.get("produktId").get("value").asText());
        assertEquals(6.0, v.get("beobachteterVerbrauchProTag").get("value").asDouble());
        assertEquals(4.0, v.get("annahmeProTag").get("value").asDouble());
        assertEquals("POST", ex.getIn().getHeader(Exchange.HTTP_METHOD));
    }

    @Test
    void ohneAnnahmeKeinAufruf() {
        assertThrows(IllegalArgumentException.class,
                () -> new SprungNachrichtBody("Esper_Verbrauchssprung_Team2").process(sprung(null)));
    }
}
