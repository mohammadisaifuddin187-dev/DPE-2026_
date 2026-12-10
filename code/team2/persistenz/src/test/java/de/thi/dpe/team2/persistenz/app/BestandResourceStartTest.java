// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.persistenz.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** T2-05: Pro Meldung genau ein Start. Erst die Bedingung, nur wenn dabei nichts startet, die Nachricht. */
class BestandResourceStartTest {

    private static final Map<String, Object> VARIABLEN = Map.of("bestandMenge", 25, "mindestbestand", 40);

    /** Ersatz für die Engine: merkt sich die Aufrufe und antwortet wie vorgegeben. */
    static class EngineAttrappe extends EngineClient {
        String bedingtGestartet;
        boolean bedingungFehler;
        final List<String> aufrufe = new ArrayList<>();

        @Override
        public String bedingungAuswerten(String prozess, String businessKey, Map<String, Object> variablen) {
            aufrufe.add("condition");
            if (bedingungFehler) {
                throw new IllegalStateException("Engine antwortet auf /condition mit 400");
            }
            return bedingtGestartet;
        }

        @Override
        public String nachrichtSenden(String nachricht, String businessKey, Map<String, Object> variablen) {
            aufrufe.add("message");
            return "instanz-nachricht";
        }
    }

    private static BestandResource resource(EngineAttrappe engine) {
        BestandResource r = new BestandResource();
        r.engine = engine;
        return r;
    }

    @Test
    void unterMindestbestandNurDerBedingteStart() {
        EngineAttrappe engine = new EngineAttrappe();
        engine.bedingtGestartet = "instanz-bedingt";

        BestandResource.Start start = resource(engine).starten("PH-0001:TP-M", VARIABLEN);

        assertEquals(BestandResource.START_BEDINGT, start.startereignis());
        assertEquals("instanz-bedingt", start.instanz());
        // keine zweite Instanz über die Nachricht
        assertEquals(List.of("condition"), engine.aufrufe);
    }

    @Test
    void sonstDerNachrichtenstart() {
        EngineAttrappe engine = new EngineAttrappe();

        BestandResource.Start start = resource(engine).starten("PH-0001:TP-M", VARIABLEN);

        assertEquals(BestandResource.START_NACHRICHT, start.startereignis());
        assertEquals("instanz-nachricht", start.instanz());
        assertEquals(List.of("condition", "message"), engine.aufrufe);
    }

    @Test
    void bedingungNichtAuswertbarDannNachrichtenstart() {
        EngineAttrappe engine = new EngineAttrappe();
        engine.bedingungFehler = true;

        BestandResource.Start start = resource(engine).starten("PH-0001:TP-M", VARIABLEN);

        assertEquals(BestandResource.START_NACHRICHT, start.startereignis());
        assertEquals(List.of("condition", "message"), engine.aufrufe);
    }
}
