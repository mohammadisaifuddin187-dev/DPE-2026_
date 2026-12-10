// Verantwortlich: Amar
package de.thi.dpe.team2.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.camel.Exchange;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.support.DefaultExchange;
import org.junit.jupiter.api.Test;

class LieferantRouteTest {

    @Test
    void bestellantwortWirdZuMessageBody() throws Exception {
        String body = LieferantRoute.nachricht("Lieferant_Bestellantwort_Team2",
                "{\"businessKey\":\"PH-0001:TP-M\",\"bestellantwortStatus\":\"BESTAETIGT\",\"packungen\":3}");
        assertEquals("{\"messageName\":\"Lieferant_Bestellantwort_Team2\",\"businessKey\":\"PH-0001:TP-M\","
                + "\"processVariables\":{\"bestellantwortStatus\":{\"value\":\"BESTAETIGT\",\"type\":\"String\"},"
                + "\"packungen\":{\"value\":3,\"type\":\"Long\"},"
                + "\"bestellung\":{\"value\":\"{\\\"bestellantwortStatus\\\":\\\"BESTAETIGT\\\",\\\"packungen\\\":3}\",\"type\":\"String\"}},"
                + "\"resultEnabled\":true}", body);
    }

    @Test
    void xmlVonLf0001() throws Exception {
        String json = XmlJson.xmlZuJson("<bestellantwort><businessKey>PH-0001:TP-M</businessKey>"
                + "<bestellantwortStatus>NICHT_VERFUEGBAR</bestellantwortStatus></bestellantwort>");
        assertEquals("{\"messageName\":\"Lieferant_Bestellantwort_Team2\",\"businessKey\":\"PH-0001:TP-M\","
                + "\"processVariables\":{\"bestellantwortStatus\":{\"value\":\"NICHT_VERFUEGBAR\",\"type\":\"String\"},"
                + "\"bestellung\":{\"value\":\"{\\\"bestellantwortStatus\\\":\\\"NICHT_VERFUEGBAR\\\"}\",\"type\":\"String\"}},"
                + "\"resultEnabled\":true}", LieferantRoute.nachricht("Lieferant_Bestellantwort_Team2", json));
    }

    @Test
    void versandmeldungSetztLieferung() throws Exception {
        String body = LieferantRoute.nachricht("Lieferant_Versandmeldung_Team2",
                "{\"businessKey\":\"PH-0001:TP-M\",\"sendungsnummer\":\"S-4711\"}");
        assertEquals("{\"messageName\":\"Lieferant_Versandmeldung_Team2\",\"businessKey\":\"PH-0001:TP-M\","
                + "\"processVariables\":{\"sendungsnummer\":{\"value\":\"S-4711\",\"type\":\"String\"},"
                + "\"lieferung\":{\"value\":\"{\\\"sendungsnummer\\\":\\\"S-4711\\\"}\",\"type\":\"String\"}},"
                + "\"resultEnabled\":true}", body);
    }

    @Test
    void ohneBusinessKeyFehler() {
        assertThrows(IllegalArgumentException.class,
                () -> LieferantRoute.nachricht("Lieferant_Versandmeldung_Team2", "{\"lieferdatum\":\"2026-12-05\"}"));
    }

    // T2-25: gleiche ereignisId erst nach erfolgreicher Zustellung als doppelt erkannt, ohne ereignisId nie
    @Test
    void doppelteEreignisIdErkannt() throws Exception {
        Exchange e = new DefaultExchange(new DefaultCamelContext());
        e.setProperty("ereignisId", LieferantRoute.ereignisId("{\"businessKey\":\"K\",\"ereignisId\":\"test-t2-25\"}"));
        assertFalse(LieferantRoute.doppelt(e));
        LieferantRoute.merken(e);
        assertTrue(LieferantRoute.doppelt(e));

        Exchange ohne = new DefaultExchange(new DefaultCamelContext());
        ohne.setProperty("ereignisId", LieferantRoute.ereignisId("{\"businessKey\":\"K\"}"));
        assertNull(ohne.getProperty("ereignisId"));
        LieferantRoute.merken(ohne);
        assertFalse(LieferantRoute.doppelt(ohne));
    }
}
