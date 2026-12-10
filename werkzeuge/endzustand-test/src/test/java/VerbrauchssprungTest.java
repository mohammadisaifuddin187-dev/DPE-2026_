// Verantwortlich: Mohammed (T2-18 Verbrauchssprung, Vorschlag)
// Startet T2_Verbrauchssprung genau so, wie es die Camel-Route im Modul eventing tut (Nachricht Esper_Verbrauchssprung_Team2
// mit Business Key und vier Variablen), und prüft beide Wege der DMN bis zum Endereignis.
// Start: cd werkzeuge/endzustand-test && mvn test -Dtest=VerbrauchssprungTest
import org.camunda.bpm.engine.*;
import org.camunda.bpm.engine.impl.cfg.StandaloneInMemProcessEngineConfiguration;
import org.camunda.bpm.engine.task.Task;
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.camunda.spin.plugin.impl.SpinProcessEnginePlugin;
import org.junit.jupiter.api.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class VerbrauchssprungTest {
  static final Path DIR = Paths.get(System.getProperty("modelDir", "../../prozesse/team2"));
  static final String NACHRICHT = "Esper_Verbrauchssprung_Team2";
  ProcessEngine engine; RuntimeService rt; TaskService tasks; HistoryService hist;

  @BeforeAll void deployen() throws Exception {
    StandaloneInMemProcessEngineConfiguration c = new StandaloneInMemProcessEngineConfiguration();
    c.setJdbcUrl("jdbc:h2:mem:verbrauchssprung;DB_CLOSE_DELAY=-1"); c.setHistory("full"); c.setJobExecutorActivate(false);
    c.setProcessEnginePlugins(new ArrayList<>(List.of(new ConnectProcessEnginePlugin(), new SpinProcessEnginePlugin())));
    engine = c.buildProcessEngine();
    rt = engine.getRuntimeService(); tasks = engine.getTaskService(); hist = engine.getHistoryService();
    var d = engine.getRepositoryService().createDeployment().name("team2");
    try (var s = Files.list(DIR)) { for (Path p : s.filter(p -> p.toString().matches(".*\\.(bpmn|dmn|js)$")).toList())
      d.addInputStream(p.getFileName().toString(), Files.newInputStream(p)); }
    d.deploy();
  }

  @AfterAll void stoppen() { engine.close(); }

  /** Wie SprungNachrichtBody: POST /engine-rest/message mit messageName, businessKey und processVariables. */
  String melden(String key, double beobachtet, double annahme) {
    String[] teile = key.split(":");
    return rt.createMessageCorrelation(NACHRICHT).processInstanceBusinessKey(key)
        .setVariable("pflegehaushaltId", teile[0]).setVariable("produktId", teile[1])
        .setVariable("beobachteterVerbrauchProTag", beobachtet).setVariable("annahmeProTag", annahme)
        .correlateWithResult().getProcessInstance().getId();
  }

  void pruefen(String pi, String aufgabe, String stufe, String ende) {
    Task t = tasks.createTaskQuery().processInstanceId(pi).singleResult();
    assertNotNull(t, "keine Benutzeraufgabe");
    assertEquals(aufgabe, t.getTaskDefinitionKey());
    assertEquals(stufe, rt.getVariable(pi, "sprungStufe"));
    assertTrue(tasks.getIdentityLinksForTask(t.getId()).stream().anyMatch(l -> "pruefstelle".equals(l.getGroupId())),
        "Aufgabe gehört der Prüfstelle");
    tasks.complete(t.getId(), Map.of("pruefnotiz", "Test"));
    var h = hist.createHistoricActivityInstanceQuery().processInstanceId(pi).activityType("noneEndEvent").singleResult();
    assertNotNull(h, "Instanz nicht beendet");
    assertEquals(ende, h.getActivityId());
  }

  @Test void nachrichtStartetEigenenProzessNichtDenHauptprozess() {
    String pi = melden("PH-0001:TP-M", 6.0, 4.0);
    var inst = rt.createProcessInstanceQuery().processInstanceId(pi).singleResult();
    assertEquals("T2_Verbrauchssprung", engine.getRepositoryService().getProcessDefinition(inst.getProcessDefinitionId()).getKey());
    assertEquals("PH-0001:TP-M", inst.getBusinessKey());
    // T2-004: kein Esper-Start des Hauptprozesses
    assertEquals(0, rt.createProcessInstanceQuery().processDefinitionKey("T2_Materialversorgung").count());
    tasks.complete(tasks.createTaskQuery().processInstanceId(pi).singleResult().getId(), Map.of("pruefnotiz", "Test"));
  }

  @Test void deutlicherSprungVersorgungsprofilPruefen() {
    pruefen(melden("PH-0002:TP-M", 6.0, 4.0), "UT_Profil", "DEUTLICH", "End_Geprueft");     // 1,5-fach (Grenze)
  }

  @Test void starkerSprungBeimPflegehaushaltNachfragen() {
    pruefen(melden("PH-0003:TP-M", 8.0, 4.0), "UT_Rueckfrage", "STARK", "End_Rueckfrage");  // 2-fach (Grenze)
  }

  @Test void knappUnterDoppeltIstNochDeutlich() {
    pruefen(melden("PH-0004:TP-M", 7.9, 4.0), "UT_Profil", "DEUTLICH", "End_Geprueft");
  }

  @Test void unterAnderthalbfachKeineStilleAntwort() {
    // Esper meldet erst ab 1,5-fach. Kommt trotzdem weniger an, soll es auffallen statt still weiterzulaufen.
    assertThrows(ProcessEngineException.class, () -> melden("PH-0005:TP-M", 5.0, 4.0));
  }
}
