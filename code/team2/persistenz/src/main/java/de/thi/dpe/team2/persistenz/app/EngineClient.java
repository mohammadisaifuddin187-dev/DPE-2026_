// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.persistenz.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Spricht mit der REST-API von CIB seven: Nachricht korrelieren (POST /message, T2-04) und die Bedingung der
 * bedingten Startereignisse auswerten lassen (POST /condition, T2-05). Welcher Start oder welche wartende
 * Empfangsaufgabe passt, entscheidet die Engine selbst.
 */
@ApplicationScoped
public class EngineClient {

    @ConfigProperty(name = "team2.engine.rest-url")
    String restUrl;

    @Inject
    ObjectMapper json;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    /**
     * Korreliert eine Nachricht mit der Engine.
     *
     * @return ID der gestarteten bzw. getroffenen Prozessinstanz (oder null, wenn die Engine keine liefert)
     */
    public String nachrichtSenden(String nachrichtenName, String businessKey, Map<String, Object> variablen) {
        ObjectNode body = json.createObjectNode();
        body.put("messageName", nachrichtenName);
        body.put("businessKey", businessKey);
        body.put("resultEnabled", true);
        variablenSetzen(body.putObject("processVariables"), variablen);

        JsonNode ergebnis = senden("/message", body);
        JsonNode erstes = ergebnis.isArray() && ergebnis.size() > 0 ? ergebnis.get(0) : ergebnis;
        String id = erstes.path("processInstance").path("id").asText(null);
        return id != null ? id : erstes.path("execution").path("processInstanceId").asText(null);
    }

    /**
     * T2-05: Die Engine wertet die Bedingungen der bedingten Startereignisse des Prozesses aus (POST /condition).
     * Die Engine überwacht keine Tabellen, deshalb muss das nach einer Bestandsänderung jemand anstoßen.
     * Nur die neueste Version des angegebenen Prozesses wird geprüft, nicht die Modelle anderer Teams.
     *
     * @return ID der gestarteten Instanz oder null, wenn keine Bedingung erfüllt war
     */
    public String bedingungAuswerten(String prozessSchluessel, String businessKey, Map<String, Object> variablen) {
        ObjectNode body = json.createObjectNode();
        body.put("businessKey", businessKey);
        body.put("processDefinitionId", prozessDefinitionId(prozessSchluessel));
        variablenSetzen(body.putObject("variables"), variablen);

        JsonNode gestartet = senden("/condition", body);
        return gestartet.isArray() && gestartet.size() > 0 ? gestartet.get(0).path("id").asText(null) : null;
    }

    /** ID der neuesten deployten Version eines Prozesses (GET /process-definition/key/{key}). */
    private String prozessDefinitionId(String prozessSchluessel) {
        return senden("/process-definition/key/" + prozessSchluessel, null).path("id").asText();
    }

    /** Variablen im Format der REST-API: {"name": {"value": ..., "type": ...}}. */
    private static void variablenSetzen(ObjectNode ziel, Map<String, Object> variablen) {
        variablen.forEach((name, wert) -> {
            ObjectNode v = ziel.putObject(name);
            v.putPOJO("value", wert);
            v.put("type", typ(wert));
        });
    }

    /** GET (ohne Body) oder POST mit JSON-Body; jede andere Antwort als 200 gilt als Fehler. */
    private JsonNode senden(String pfad, ObjectNode body) {
        try {
            HttpRequest.Builder anfrage = HttpRequest.newBuilder(URI.create(restUrl + pfad))
                    .header("Content-Type", "application/json");
            if (body == null) {
                anfrage.GET();
            } else {
                anfrage.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            }
            HttpResponse<String> antwort = http.send(anfrage.build(), HttpResponse.BodyHandlers.ofString());
            if (antwort.statusCode() != 200) {
                throw new IllegalStateException("Engine antwortet auf " + pfad + " mit " + antwort.statusCode()
                        + ": " + antwort.body());
            }
            return json.readTree(antwort.body());
        } catch (IOException e) {
            throw new IllegalStateException("Engine nicht erreichbar: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Anfrage an die Engine unterbrochen", e);
        }
    }

    /** Variablentyp für die REST-API von Camunda 7 / CIB seven. */
    private static String typ(Object wert) {
        if (wert instanceof Integer) {
            return "Integer";
        }
        if (wert instanceof Long) {
            return "Long";
        }
        if (wert instanceof Boolean) {
            return "Boolean";
        }
        if (wert instanceof Number) {
            return "Double";
        }
        return "String";
    }
}
