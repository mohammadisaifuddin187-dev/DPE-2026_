// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.persistenz.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.jms.Connection;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSException;
import jakarta.jms.MessageProducer;
import jakarta.jms.Session;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * T2-37: Jede gespeicherte Bestandsänderung geht als Ereignis in die Queue Team2_Bestandsereignis_Esper.
 * Das Modul eventing (T2-18, Mohammed) liest sie dort und erkennt mit Esper einen Verbrauchssprung.
 * <p>
 * Aufbau wie in Stiehls JMS-Beispiel (Deck 09, Folien 11-13): ConnectionFactory, Connection, Session, Queue, Producer,
 * TextMessage. Das Format ist mit Mohammed abgestimmt (code/team2/eventing/README.md, "Ereignisformat").
 */
@ApplicationScoped
public class BestandsereignisQueue {

    /** Ortszeit ohne Zeitzone, so liest das Modul eventing den Zeitpunkt (LocalDateTime.parse). */
    static final DateTimeFormatter ZEITPUNKT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final ObjectMapper JSON = new ObjectMapper();

    @ConfigProperty(name = "camel.component.activemq.broker-url")
    String url;
    @ConfigProperty(name = "camel.component.activemq.username")
    String user;
    @ConfigProperty(name = "camel.component.activemq.password")
    Optional<String> password;
    @ConfigProperty(name = "team2.persistenz.queue-bestandsereignis")
    String queue;

    /** Legt ein Bestandsereignis in die Queue. Klappt das nicht, kommt eine IllegalStateException. */
    public void senden(String pflegehaushaltId, String produktId, int menge, LocalDateTime zeitpunkt,
                       BigDecimal verbrauchProTag) {
        String text = json(pflegehaushaltId, produktId, menge, zeitpunkt, verbrauchProTag);
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(user, password.orElse(""), url);
        try (Connection connection = factory.createConnection();
             Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
             MessageProducer producer = session.createProducer(session.createQueue(queue))) {
            connection.start();
            // PERSISTENT: Das Ereignis übersteht einen Neustart von ActiveMQ (wie im Modul eventing)
            producer.setDeliveryMode(DeliveryMode.PERSISTENT);
            producer.send(session.createTextMessage(text));
        } catch (JMSException e) {
            throw new IllegalStateException("Bestandsereignis nicht in die Queue " + queue + " geschrieben: "
                    + e.getMessage(), e);
        }
    }

    /**
     * Text der Nachricht, z. B.
     * {"pflegehaushaltId":"PH-0001","produktId":"TP-M","menge":108,"zeitpunkt":"2026-12-02T08:00:00","verbrauchProTag":4.00}
     */
    static String json(String pflegehaushaltId, String produktId, int menge, LocalDateTime zeitpunkt,
                       BigDecimal verbrauchProTag) {
        ObjectNode n = JSON.createObjectNode();
        n.put("pflegehaushaltId", pflegehaushaltId);
        n.put("produktId", produktId);
        n.put("menge", menge);
        n.put("zeitpunkt", zeitpunkt.format(ZEITPUNKT));
        n.put("verbrauchProTag", verbrauchProTag);
        return n.toString();
    }
}
