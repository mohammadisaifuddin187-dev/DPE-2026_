// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.jms.Connection;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSException;
import jakarta.jms.MessageProducer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Schreibt den Sprung in die ActiveMQ-Queue (Deck 10 Folie 36: JMS, Werte als Properties).
 * PERSISTENT statt NON_PERSISTENT, damit ein Sprung einen Neustart von ActiveMQ übersteht.
 */
@ApplicationScoped
public class SprungQueue {

    @ConfigProperty(name = "camel.component.activemq.broker-url")
    String url;
    @ConfigProperty(name = "camel.component.activemq.username")
    String user;
    @ConfigProperty(name = "camel.component.activemq.password")
    java.util.Optional<String> password;
    @ConfigProperty(name = "team2.eventing.queue-sprung")
    String queue;

    public void senden(VerbrauchssprungSubscriber.Sprung sprung) {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(user, password.orElse(""), url);
        try (Connection connection = factory.createConnection();
             Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
             MessageProducer producer = session.createProducer(session.createQueue(queue))) {
            connection.start();
            producer.setDeliveryMode(DeliveryMode.PERSISTENT);
            TextMessage msg = session.createTextMessage();
            msg.setStringProperty("pflegehaushaltId", sprung.pflegehaushaltId());
            msg.setStringProperty("produktId", sprung.produktId());
            msg.setDoubleProperty("beobachtetProTag", sprung.beobachtetProTag());
            msg.setDoubleProperty("annahmeProTag", sprung.annahmeProTag());
            producer.send(msg);
        } catch (JMSException e) {
            throw new IllegalStateException("Sprung konnte nicht in die Queue geschrieben werden", e);
        }
    }
}
