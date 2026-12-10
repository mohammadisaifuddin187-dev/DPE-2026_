// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

import com.fasterxml.jackson.core.JsonProcessingException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.http.base.HttpOperationFailedException;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/** T2-18: Bestandsereignis-Queue -> Esper -> Sprung-Queue -> Camel -> POST /engine-rest/message. */
@ApplicationScoped
public class EventingRoute extends RouteBuilder {

    @Inject
    EventingService service;
    @ConfigProperty(name = "team2.eventing.queue-bestand")
    String queueBestand;
    @ConfigProperty(name = "team2.eventing.queue-sprung")
    String queueSprung;
    @ConfigProperty(name = "team2.eventing.queue-fehler")
    String queueFehler;
    @ConfigProperty(name = "team2.eventing.nachricht")
    String nachricht;
    @ConfigProperty(name = "team2.engine.rest-url")
    String engine;

    @Override
    public void configure() {
        // Engine lehnt ab (z. B. keine passende Instanz): Wiederholen hilft nicht, Nachricht sofort ablegen
        onException(HttpOperationFailedException.class).handled(true).useOriginalMessage()
                .log("[debug] ✗ Engine: HTTP ${exception.statusCode} ${exception.responseBody}")
                .to("activemq:queue:" + queueFehler);
        // Engine nicht erreichbar: dreimal wiederholen, dann ablegen
        onException(IOException.class).maximumRedeliveries(3).redeliveryDelay(5000).handled(true).useOriginalMessage()
                .log("[debug] ✗ Engine: ${exception.message}")
                .to("activemq:queue:" + queueFehler);
        // Kaputtes JSON (ist auch eine IOException) und alles andere: ursprüngliche Nachricht sofort ablegen
        onException(JsonProcessingException.class, Exception.class).handled(true).useOriginalMessage()
                .log("[debug] ✗ Eventing: ${exception.message}")
                .to("activemq:queue:" + queueFehler);

        from("activemq:queue:" + queueBestand).routeId("t2-bestand-zu-esper")
                .convertBodyTo(String.class)
                .log("[debug] Bestandsereignis: ${body}")
                .process(e -> service.bestandsereignis(e.getMessage().getBody(String.class)));

        // Aufbau wie StartTempAlertProcess (Deck 10 Folie 38)
        from("activemq:queue:" + queueSprung).routeId("t2-sprung-zu-prozess")
                .log("[debug] Verbrauchssprung erkannt: ${header.pflegehaushaltId} ${header.produktId}, "
                        + "${header.beobachtetProTag} statt ${header.annahmeProTag} pro Tag")
                .process(new SprungNachrichtBody(nachricht))
                .to(engine + "/message")
                .log("[debug] Nachricht an die Engine: HTTP ${header.CamelHttpResponseCode}");
    }
}
