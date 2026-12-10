// Verantwortlich: Saifudin Mohammadi
// Ende-Listener für alle Aufgaben und Nachrichten-Endereignisse mit HTTP-Konnektor
// (eingebunden mit resource="deployment://t2_antwort_uebernehmen.js").
// Wie Stiehl 06 Folien 53-58: Antwort des REST-Dienstes mit Spin lesen und die Felder als Prozessvariablen setzen.
// Der Konnektor legt Statuscode und Antwort in t2Status und t2Antwort ab (outputParameter).
// Bei einem Fehler (Status nicht 2xx) wird eine Ausnahme geworfen: Die Engine wiederholt die Aufgabe (R3/PT10S),
// danach entsteht ein Incident im Cockpit. Ausnahme T2-25: Aufgaben mit Error-Boundary gehen in den Fehlerweg.
var status = execution.getVariable("t2Status");
var text = execution.getVariable("t2Antwort");
execution.removeVariable("t2Status");
execution.removeVariable("t2Antwort");

if (status == null || status < 200 || status >= 300) {
  var meldung = "REST-Dienst antwortet mit HTTP " + status + ": " + text;
  // T2-25 (Amar): Beim letzten Versuch und mit angehefteter Error-Boundary wird daraus ein BPMN-Fehler (Fehlerweg im
  // Modell). Ohne Error-Boundary nie, sonst würde die Instanz still enden.
  // Erst Boundary prüfen: Mehrfach-Instanzen (Prüfterminplanung) haben mehrere Jobs je Aktivität.
  if (hatFehlerBoundary() && letzterVersuch()) {
    var BpmnError = Java.type("org.cibseven.bpm.engine.delegate.BpmnError");
    // Kurz halten: landet in t2Fehler und im Formular der IT-Aufgabe (Antworttext von ActiveMQ ist eine HTML-Seite)
    throw new BpmnError("T2_UEBERMITTLUNG", "Senden nach 3 Versuchen fehlgeschlagen: HTTP " + status);
  }
  throw new Error(meldung);
}

// Retries des laufenden Jobs (asyncBefore): R3 heißt 3 Versuche mit 3, 2, 1 verbleibenden Retries.
function letzterVersuch() {
  var job = execution.getProcessEngineServices().getManagementService().createJobQuery()
      .processInstanceId(execution.getProcessInstanceId()).activityId(execution.getCurrentActivityId()).singleResult();
  return job != null && job.getRetries() <= 1;
}

function hatFehlerBoundary() {
  var Boundary = Java.type("org.cibseven.bpm.model.bpmn.instance.BoundaryEvent");
  var FehlerDef = Java.type("org.cibseven.bpm.model.bpmn.instance.ErrorEventDefinition");
  var grenzen = execution.getBpmnModelInstance().getModelElementsByType(Boundary.class).iterator();
  while (grenzen.hasNext()) {
    var g = grenzen.next();
    if (g.getAttachedTo().getId() == execution.getCurrentActivityId()) {
      var defs = g.getEventDefinitions().iterator();
      while (defs.hasNext()) {
        if (FehlerDef.class.isInstance(defs.next())) return true;
      }
    }
  }
  return false;
}

// Nur JSON-Objekte übernehmen. Die ActiveMQ-REST-API (Nachrichten an die Pflege-App) antwortet mit Text, da gibt es
// nichts zu übernehmen, nur der Status zählt.
if (text != null && String(text).trim().charAt(0) === "{") {
  var antwort = S(text);
  var namen = antwort.fieldNames();
  for (var i = 0; i < namen.size(); i++) {
    var name = namen.get(i);
    var feld = antwort.prop(name);
    if (feld.isNull()) {
      execution.setVariable(name, null);
    } else if (feld.isBoolean()) {
      execution.setVariable(name, feld.boolValue());
    } else if (feld.isNumber()) {
      execution.setVariable(name, feld.numberValue());
    } else if (feld.isString()) {
      execution.setVariable(name, feld.stringValue());
    } else {
      // Objekte und Listen als JSON-Text, z. B. für spätere Erweiterungen
      execution.setVariable(name, feld.toString());
    }
  }
}
