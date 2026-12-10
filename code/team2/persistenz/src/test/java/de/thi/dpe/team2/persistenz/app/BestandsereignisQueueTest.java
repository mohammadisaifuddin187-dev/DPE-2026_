// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.persistenz.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** T2-37: Das Ereignis hat genau das Format, das das Modul eventing erwartet (eventing/README.md). */
class BestandsereignisQueueTest {

    @Test
    void formatWieImModulEventing() throws Exception {
        String text = BestandsereignisQueue.json("PH-0001", "TP-M", 108,
                LocalDateTime.of(2026, 12, 2, 8, 0), new BigDecimal("4.00"));
        JsonNode n = new ObjectMapper().readTree(text);

        assertEquals("PH-0001", n.get("pflegehaushaltId").asText());
        assertEquals("TP-M", n.get("produktId").asText());
        // eventing verlangt eine ganze Zahl für menge und eine Zahl für verbrauchProTag
        assertTrue(n.get("menge").isInt());
        assertEquals(108, n.get("menge").asInt());
        assertTrue(n.get("verbrauchProTag").isNumber());
        assertEquals(4.0, n.get("verbrauchProTag").asDouble());
        // eventing liest den Zeitpunkt mit LocalDateTime.parse
        assertEquals("2026-12-02T08:00:00", n.get("zeitpunkt").asText());
        assertEquals(LocalDateTime.of(2026, 12, 2, 8, 0), LocalDateTime.parse(n.get("zeitpunkt").asText()));
    }
}
