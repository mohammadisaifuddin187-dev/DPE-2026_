// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Startet Esper und gibt die Bestandsereignisse (JSON aus der Queue) hinein. */
@Startup // Regel beim Hochfahren laden, sonst wartet das erste Ereignis darauf
@ApplicationScoped
public class EventingService {

    @Inject
    ObjectMapper json;
    @Inject
    SprungQueue sprungQueue;

    private SprungErkennung esper;

    @PostConstruct
    void start() {
        esper = new SprungErkennung(new VerbrauchssprungSubscriber(sprungQueue::senden));
    }

    @PreDestroy
    void stop() {
        esper.close();
    }

    /** Ungültige Ereignisse landen über die Route in der Fehler-Queue. */
    public void bestandsereignis(String body) throws JsonProcessingException {
        JsonNode n = json.readTree(body);
        for (String feld : new String[] {"pflegehaushaltId", "produktId", "menge", "zeitpunkt", "verbrauchProTag"}) {
            if (!n.hasNonNull(feld)) {
                throw new IllegalArgumentException("Bestandsereignis ohne " + feld);
            }
        }
        if (!n.get("menge").isInt() || !n.get("verbrauchProTag").isNumber()) {
            throw new IllegalArgumentException("menge und verbrauchProTag müssen Zahlen sein");
        }
        long ms = LocalDateTime.parse(n.get("zeitpunkt").asText())
                .atZone(ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli();
        esper.sendEvent(new BestandEvent(n.get("pflegehaushaltId").asText(), n.get("produktId").asText(),
                n.get("menge").asInt(), ms, n.get("verbrauchProTag").asDouble()));
    }
}
