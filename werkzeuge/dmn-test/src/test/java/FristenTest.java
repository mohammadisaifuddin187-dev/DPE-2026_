// Verantwortlich: Mohammed (T2-34 Fristen als DMN)
// Team 2: prüft die Entscheidungstabelle T2_Fristen.dmn ohne Prozess-Engine, nur mit der DMN-Engine.
// Start: cd werkzeuge/dmn-test && mvn test -Dtest=FristenTest
import org.camunda.bpm.dmn.engine.*;
import org.camunda.bpm.engine.variable.Variables;
import org.junit.jupiter.api.*;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class FristenTest {
  static final Path DIR = Paths.get(System.getProperty("modelDir", "../../prozesse/team2"));
  DmnEngine dmn; DmnDecision fristen;

  @BeforeAll void setup() throws Exception {
    dmn = DmnEngineConfiguration.createDefaultDmnEngineConfiguration().buildEngine();
    try (InputStream in = Files.newInputStream(DIR.resolve("T2_Fristen.dmn"))) { fristen = dmn.parseDecision("Fristen", in); }
  }

  DmnDecisionResultEntries frist(String art) {
    var r = dmn.evaluateDecision(fristen, Variables.createVariables().putValue("fristArt", art)).getSingleResult();
    System.out.println("  Frist " + art + " -> " + (r == null ? "keine Regel" : r.getEntryMap()));
    return r;
  }

  @Test void jedeFristHatDauerUndQuelle() {
    Map<String,String> erwartet = new LinkedHashMap<>();
    erwartet.put("LIEFERANT_ANTWORT", "P1D"); erwartet.put("KUNDENENTSCHEIDUNG", "P3D"); erwartet.put("VERSAND", "P5D");
    erwartet.put("LIEFERBESTAETIGUNG", "P3D"); erwartet.put("KLAERUNG", "P7D");
    erwartet.forEach((art, dauer) -> {
      var r = frist(art);
      assertNotNull(r, art + ": keine Regel");
      assertEquals(dauer, r.getEntry("fristDauer"), art);
      // Handbuch 5.6: jede Regel hat eine Quelle oder ist als Projektannahme gekennzeichnet
      String quelle = r.getEntry("fristQuelle");
      assertTrue(quelle != null && !quelle.isBlank(), art + ": Quelle fehlt");
      // Die Engine liest timeDuration als ISO-8601-Dauer, ein Tippfehler würde erst zur Laufzeit auffallen
      assertDoesNotThrow(() -> java.time.Period.parse(dauer), art + ": keine gültige ISO-8601-Dauer");
    });
  }

  @Test void unbekannteFristArtGibtKeinErgebnis() {
    // Kein stiller Standardwert: ein Tippfehler im BPMN soll auffallen (Incident), nicht mit falscher Frist weiterlaufen
    assertNull(frist("UNBEKANNT"));
  }

  /** Bis Saifudin die Regelaufgaben einbaut, stehen die Fristen noch fest im BPMN. Der Test stellt sicher, dass beide Stellen gleich sind. */
  @Test void dmnStimmtMitBpmnUeberein() throws Exception {
    Map<String,String[]> stelle = Map.of(
      "LIEFERANT_ANTWORT", new String[]{"T2_Bestellabwicklung.bpmn", "B_Frist"},
      "KUNDENENTSCHEIDUNG", new String[]{"T2_Kundenentscheidung.bpmn", "B_Frist"},
      "VERSAND", new String[]{"T2_Lieferpruefung.bpmn", "B_Versand"},
      "LIEFERBESTAETIGUNG", new String[]{"T2_Lieferpruefung.bpmn", "B_Bestaetigung"},
      "KLAERUNG", new String[]{"T2_Lieferpruefung.bpmn", "B_Klaerung"});
    for (var e : stelle.entrySet()) {
      String xml = Files.readString(DIR.resolve(e.getValue()[0]));
      Matcher m = Pattern.compile("<bpmn:boundaryEvent id=\"" + e.getValue()[1] + "\".*?<bpmn:timeDuration[^>]*>([^<]+)</bpmn:timeDuration>", Pattern.DOTALL).matcher(xml);
      assertTrue(m.find(), e.getValue()[0] + ": Grenzereignis " + e.getValue()[1] + " nicht gefunden");
      String imBpmn = m.group(1).trim();
      if (imBpmn.startsWith("${")) continue; // schon auf die DMN umgestellt
      assertEquals(frist(e.getKey()).getEntry("fristDauer"), imBpmn, e.getKey() + ": DMN und " + e.getValue()[0] + " unterscheiden sich");
    }
  }
}
