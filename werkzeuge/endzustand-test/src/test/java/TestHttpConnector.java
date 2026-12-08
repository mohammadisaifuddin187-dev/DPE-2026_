// Verantwortlich: Saifudin Mohammadi
// Ersetzt im Test den echten HTTP-Konnektor von CIB seven (connectorId "http-connector").
// Statt die REST-Dienste aufzurufen, antwortet er mit den Werten des Testfalls. Die Aufgabe erkennt er am Ende der URL,
// z. B. http://localhost:8092/prozesslogik/reichweite-berechnen -> Testfall-Werte von "t2-reichweite-berechnen".
// So prüft der Test das echte BPMN mit Konnektor, JavaScript-Payload und Antwort-Skript, nur ohne Netzwerk.
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.camunda.connect.impl.AbstractConnector;
import org.camunda.connect.impl.AbstractConnectorRequest;
import org.camunda.connect.impl.AbstractConnectorResponse;
import org.camunda.connect.spi.Connector;
import org.camunda.connect.spi.ConnectorResponse;

public class TestHttpConnector extends AbstractConnector<TestHttpConnector.Anfrage, TestHttpConnector.Antwort> {

  /** Antworten des aktuellen Testfalls: "t2-<aufgabe>" -> Variablen. */
  static volatile Map<String, Map<String, Object>> antworten = Map.of();
  /** Alle Aufrufe (URL und Payload), zum Nachsehen bei Fehlern. */
  static final List<String> aufrufe = Collections.synchronizedList(new ArrayList<>());

  /** Engine des Tests, für Nachrichten an /engine-rest/message. */
  static volatile org.camunda.bpm.engine.RuntimeService runtime;

  private static final ObjectMapper JSON = new ObjectMapper();

  public TestHttpConnector() {
    super("http-connector");
  }

  @Override
  public Anfrage createRequest() {
    return new Anfrage(this);
  }

  @Override
  public ConnectorResponse execute(Anfrage anfrage) {
    String url = anfrage.getRequestParameter("url");
    Object payload = anfrage.getRequestParameter("payload");
    aufrufe.add(url + " " + payload);
    if (payload == null || !payload.toString().contains("businessKey")) {
      return new Antwort(400, "{\"fehler\":\"Payload ohne businessKey: " + payload + "\"}");
    }
    if (url.contains("/engine-rest/message")) {
      // Prüfterminplanung (T2-30): Nachricht an die REST-API der Engine -> im Test direkt in der Test-Engine starten
      try {
        Map<?, ?> n = JSON.readValue(payload.toString(), Map.class);
        Map<String, Object> werte = new java.util.HashMap<>();
        ((Map<?, ?>) n.get("processVariables")).forEach((k, w) -> werte.put((String) k, ((Map<?, ?>) w).get("value")));
        if (!Boolean.TRUE.equals(n.get("resultEnabled"))) {
          return new Antwort(204, null);   // wie CIB seven: ohne resultEnabled keine Antwort -> ${response} fehlt
        }
        String id = runtime.startProcessInstanceByMessage((String) n.get("messageName"), (String) n.get("businessKey"), werte).getId();
        return new Antwort(200, "[{\"resultType\":\"ProcessDefinition\",\"processInstance\":{\"id\":\"" + id + "\"}}]");
      } catch (JsonProcessingException e) {
        return new Antwort(400, "{\"fehler\":\"kein JSON\"}");
      }
    }
    if (url.contains("/api/message/")) {
      // Nachricht in die ActiveMQ-Queue: Basic-Auth muss gesetzt sein (Stiehl 09 Folie 21), Antwort wie ActiveMQ als Text
      Map<String, String> kopf = anfrage.getRequestParameter("headers");
      String auth = kopf == null ? null : kopf.get("Authorization");
      if (auth == null || !auth.startsWith("Basic ")) {
        return new Antwort(401, "Authorization fehlt: " + kopf);
      }
      String benutzer = new String(java.util.Base64.getDecoder().decode(auth.substring(6)), java.nio.charset.StandardCharsets.UTF_8);
      if (!benutzer.contains(":")) {
        return new Antwort(401, "Authorization ungültig: " + benutzer);
      }
      return new Antwort(200, "Message sent");
    }
    String aufgabe = url.substring(url.lastIndexOf('/') + 1);
    try {
      return new Antwort(200, JSON.writeValueAsString(antworten.getOrDefault("t2-" + aufgabe, Map.of())));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  public static class Anfrage extends AbstractConnectorRequest<Antwort> {
    public Anfrage(Connector<?> connector) {
      super(connector);
    }
  }

  public static class Antwort extends AbstractConnectorResponse {
    final int status;
    final String body;

    Antwort(int status, String body) {
      this.status = status;
      this.body = body;
    }

    @Override
    protected void collectResponseParameters(Map<String, Object> parameter) {
      parameter.put("statusCode", status);
      parameter.put("response", body);
    }
  }
}
