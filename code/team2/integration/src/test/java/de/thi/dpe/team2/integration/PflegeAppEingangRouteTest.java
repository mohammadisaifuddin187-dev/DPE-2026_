// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.camel.Exchange;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.support.DefaultExchange;
import org.junit.jupiter.api.Test;

/** T2-12: Aus den Nachrichten der Pflege-App werden die richtigen Bodys für Engine und persistenz. */
class PflegeAppEingangRouteTest {

    @Test
    void kundenentscheidungUeberVorgangId() throws Exception {
        String body = PflegeAppEingangRoute.nachrichtAnEngine("PflegeApp_Kundenentscheidung_Team2",
                "{\"ereignisId\":\"e-1\",\"vorgangId\":\"VG-T2-abc\",\"businessKey\":\"PH-0001:TP-M\","
                        + "\"entscheidung\":\"FREIGEBEN\",\"kommentar\":\"passt so\"}");
        assertEquals("{\"messageName\":\"PflegeApp_Kundenentscheidung_Team2\","
                + "\"correlationKeys\":{\"vorgangId\":{\"value\":\"VG-T2-abc\",\"type\":\"String\"}},"
                + "\"processVariables\":{\"entscheidung\":{\"value\":\"FREIGEBEN\",\"type\":\"String\"},"
                + "\"kommentar\":{\"value\":\"passt so\",\"type\":\"String\"}},"
                + "\"resultEnabled\":true}", body);
    }

    @Test
    void lieferbestaetigungOhneVorgangIdUeberBusinessKey() throws Exception {
        String body = PflegeAppEingangRoute.nachrichtAnEngine("PflegeApp_Lieferbestaetigung_Team2",
                "{\"businessKey\":\"PH-0001:TP-M\",\"lieferbefund\":\"RICHTIG\"}");
        assertEquals("{\"messageName\":\"PflegeApp_Lieferbestaetigung_Team2\",\"businessKey\":\"PH-0001:TP-M\","
                + "\"processVariables\":{\"lieferbefund\":{\"value\":\"RICHTIG\",\"type\":\"String\"}},"
                + "\"resultEnabled\":true}", body);
    }

    @Test
    void ungueltigeEntscheidungFehler() {
        assertThrows(IllegalArgumentException.class, () -> PflegeAppEingangRoute.nachrichtAnEngine(
                "PflegeApp_Kundenentscheidung_Team2", "{\"vorgangId\":\"VG-T2-abc\",\"entscheidung\":\"VIELLEICHT\"}"));
    }

    @Test
    void ohneVorgangIdUndBusinessKeyFehler() {
        assertThrows(IllegalArgumentException.class, () -> PflegeAppEingangRoute.nachrichtAnEngine(
                "PflegeApp_Lieferbestaetigung_Team2", "{\"lieferbefund\":\"FALSCH\"}"));
    }

    @Test
    void bestandsmeldungFuerPersistenz() throws Exception {
        String body = PflegeAppEingangRoute.meldungAnPersistenz(
                "{\"ereignisId\":\"e-2\",\"pflegehaushaltId\":\"PH-0001\",\"produktId\":\"TP-M\",\"menge\":25}");
        assertEquals("{\"pflegehaushaltId\":\"PH-0001\",\"produktId\":\"TP-M\",\"menge\":25}", body);
    }

    @Test
    void bestandsmeldungUnvollstaendigFehler() {
        assertThrows(IllegalArgumentException.class, () -> PflegeAppEingangRoute.meldungAnPersistenz(
                "{\"pflegehaushaltId\":\"PH-0001\",\"produktId\":\"TP-M\"}"));
        assertThrows(IllegalArgumentException.class, () -> PflegeAppEingangRoute.meldungAnPersistenz(
                "{\"pflegehaushaltId\":\"PH-0001\",\"produktId\":\"TP-M\",\"menge\":\"viele\"}"));
    }

    // T2-25: Nachrichten der Pflege-App laufen durch dieselbe Duplikat-Erkennung wie Lieferant und Team 3
    @Test
    void doppelteEreignisIdErkannt() throws Exception {
        Exchange e = new DefaultExchange(new DefaultCamelContext());
        e.setProperty("ereignisId", LieferantRoute.ereignisId(
                "{\"ereignisId\":\"test-t2-12\",\"vorgangId\":\"VG-T2-abc\",\"entscheidung\":\"FREIGEBEN\"}"));
        assertFalse(LieferantRoute.doppelt(e));
        LieferantRoute.merken(e);
        assertTrue(LieferantRoute.doppelt(e));
    }
}
