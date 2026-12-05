// Verantwortlich: Mohammed (T2-34)
// Team 2: prüft die Entscheidungstabelle T2_Fristen.dmn.
// 1. jede Fristart liefert die richtige Frist, unbekannte oder fehlende Fristart liefert nichts
// 2. jede Frist ist eine gültige ISO-8601-Dauer, die ein Timer versteht
// 3. die Fristen in der Tabelle stimmen mit den Timern im BPMN überein (solange die Timer noch feste Werte haben)
// 4. Muster für den Einbau ins BPMN: Regelaufgabe "Fristen" setzt die Variable, der Timer liest sie mit ${...}
// Start: cd werkzeuge/dmn-test && mvn test
import org.camunda.bpm.engine.*;
import org.camunda.bpm.engine.impl.cfg.StandaloneInMemProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.util.ClockUtil;
import org.camunda.bpm.engine.runtime.Job;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.engine.variable.Variables;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.BpmnModelInstance;
import org.camunda.bpm.model.bpmn.instance.BoundaryEvent;
import org.camunda.bpm.model.bpmn.instance.TimerEventDefinition;
import org.camunda.bpm.dmn.engine.DmnDecisionResult;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class FristenTest {
  ProcessEngine engine; DecisionService ds;
  static final Path DIR = Paths.get(System.getProperty("modelDir", "../../prozesse/team2"));

  @BeforeAll void setup() throws Exception {
    StandaloneInMemProcessEngineConfiguration c = new StandaloneInMemProcessEngineConfiguration();
    c.setJdbcUrl("jdbc:h2:mem:fristen;DB_CLOSE_DELAY=-1"); c.setHistory("full"); c.setJobExecutorActivate(false);
    engine = c.buildProcessEngine(); ds = engine.getDecisionService();
    engine.getRepositoryService().createDeployment().name("team2-fristen")
      .addInputStream("T2_Fristen.dmn", Files.newInputStream(DIR.resolve("T2_Fristen.dmn"))).deploy();
  }

  @AfterAll void ende() { ClockUtil.reset(); engine.close(); }

  DmnDecisionResult frist(String fristArt) {
    return ds.evaluateDecisionByKey("Fristen")
      .variables(Variables.createVariables().putValue("fristArt", fristArt)).evaluate();
  }

  @ParameterizedTest(name = "{0} -> {1}")
  @CsvSource({
    "KUNDENANTWORT,      P3D",
    "LIEFERANTENANTWORT, P1D",
    "VERSAND,            P5D",
    "LIEFERBESTAETIGUNG, P3D",
    "KLAERUNG,           P7D"
  })
  void jedeFristart(String fristArt, String erwartet) {
    var r = frist(fristArt).getSingleResult();
    assertNotNull(r, "Keine Regel für " + fristArt);
    System.out.println("  Fristen " + fristArt + " -> " + r.getEntryMap());
    assertEquals(erwartet, r.getEntry("frist"));
    assertEquals("Projektannahme", r.getEntry("fristQuelle"));
    assertFalse(((String) r.getEntry("fristBeschreibung")).isBlank());
  }

  @Test void unbekannteOderFehlendeFristart() {
    // keine Regel greift -> im Prozess entstünde ein Incident statt einer erfundenen Frist
    assertTrue(frist("ERINNERUNG").isEmpty());
    assertTrue(frist(null).isEmpty());
  }

  @Test void fristenSindGueltigeDauern() {
    for (String art : List.of("KUNDENANTWORT", "LIEFERANTENANTWORT", "VERSAND", "LIEFERBESTAETIGUNG", "KLAERUNG")) {
      String f = frist(art).getSingleResult().getEntry("frist");
      // Der Timer der Engine liest ISO 8601 (z. B. P3D). Duration.parse versteht Tage nur als "PnD" ohne Monate/Jahre.
      Duration d = Duration.parse(f);
      assertTrue(d.toDays() >= 1 && d.toDays() <= 30, art + ": Frist " + f + " ist unplausibel");
    }
  }

  /** Timer im Modell -> Fristart in der Tabelle. */
  static final String[][] TIMER = {
    {"T2_Kundenentscheidung.bpmn", "B_Frist",        "KUNDENANTWORT"},
    {"T2_Bestellabwicklung.bpmn",  "B_Frist",        "LIEFERANTENANTWORT"},
    {"T2_Lieferpruefung.bpmn",     "B_Versand",      "VERSAND"},
    {"T2_Lieferpruefung.bpmn",     "B_Bestaetigung", "LIEFERBESTAETIGUNG"},
    {"T2_Lieferpruefung.bpmn",     "B_Klaerung",     "KLAERUNG"},
  };

  @Test void tabelleUndModellPassenZusammen() throws Exception {
    for (String[] t : TIMER) {
      BpmnModelInstance m = Bpmn.readModelFromFile(DIR.resolve(t[0]).toFile());
      BoundaryEvent b = m.getModelElementById(t[1]);
      assertNotNull(b, t[0] + ": Timer " + t[1] + " fehlt");
      TimerEventDefinition td = (TimerEventDefinition) b.getEventDefinitions().iterator().next();
      String imModell = td.getTimeDuration().getTextContent().trim();
      String inTabelle = frist(t[2]).getSingleResult().getEntry("frist");
      System.out.println("  " + t[0] + " " + t[1] + ": Modell " + imModell + ", Tabelle " + inTabelle);
      // Nach dem Einbau steht im Modell ein Ausdruck wie ${frist...}. Dann gilt die Tabelle, sonst muss der Wert gleich sein.
      if (!imModell.startsWith("${")) {
        assertEquals(inTabelle, imModell, t[0] + " " + t[1] + ": Modell und Tabelle T2_Fristen weichen ab");
      }
    }
  }

  /** So wird die Tabelle im BPMN genutzt: Regelaufgabe vor dem Warten, End-Listener kopiert "frist" in eine Variable
   *  (wie bei den anderen Regelaufgaben), der Timer liest sie mit ${antwortfrist}. */
  @Test void timerLiestFristAusDerTabelle() {
    BpmnModelInstance demo = Bpmn.createExecutableProcess("T2_FristDemo").camundaHistoryTimeToLive(1)
      .startEvent()
      .businessRuleTask("T_Frist").name("Antwortfrist bestimmen").camundaDecisionRef("Fristen")
        .camundaMapDecisionResult("singleResult").camundaResultVariable("fristErgebnis")
        .camundaExecutionListenerExpression("end", "${execution.setVariable('antwortfrist', fristErgebnis.frist)}")
      .receiveTask("R_Antwort").message("Msg_Demo")
      .boundaryEvent("B_Frist").timerWithDuration("${antwortfrist}").endEvent("End_Frist")
      .moveToActivity("R_Antwort").endEvent("End_Antwort")
      .done();

    engine.getRepositoryService().createDeployment().addModelInstance("T2_FristDemo.bpmn", demo).deploy();

    Instant jetzt = Instant.parse("2026-12-05T10:00:00Z");
    ClockUtil.setCurrentTime(Date.from(jetzt));
    ProcessInstance pi = engine.getRuntimeService().startProcessInstanceByKey("T2_FristDemo", "PH-0001:TP-M",
      Variables.createVariables().putValue("fristArt", "KUNDENANTWORT"));

    assertEquals("P3D", engine.getRuntimeService().getVariable(pi.getId(), "antwortfrist"));
    Job timer = engine.getManagementService().createJobQuery().processInstanceId(pi.getId()).timers().singleResult();
    assertNotNull(timer, "Timer an 'Antwort empfangen' fehlt");
    assertEquals(Date.from(jetzt.plus(3, ChronoUnit.DAYS)), timer.getDuedate(), "Timer sollte in 3 Tagen ablaufen");
    System.out.println("  Demo: Frist aus der Tabelle P3D, Timer fällig am " + timer.getDuedate().toInstant());

    engine.getManagementService().executeJob(timer.getId());
    var h = engine.getHistoryService().createHistoricProcessInstanceQuery().processInstanceId(pi.getId()).singleResult();
    assertEquals("End_Frist", h.getEndActivityId());
  }
}
