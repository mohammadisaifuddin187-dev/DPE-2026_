"""Erzeugt T2_Verbrauchssprung.bpmn (T2-18, Vorschlag) mit dem Generator von Saifudin Mohammadi (bpmnbuilder.py).
Verantwortlich: Mohammed.
Eigene Datei, damit modelle.py und die bestehenden Modelle unverändert bleiben. Start: python verbrauchssprung.py
"""
import os, sys
sys.path.insert(0, os.path.dirname(__file__))
from bpmnbuilder import Process, Collab, build

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', '..', 'prozesse', 'team2')
T2 = 'Materialversorgung (Team 2)'  # wie in modelle.py

# ---------------------------------------------------------------- Verbrauchssprung (T2-18)
# Verantwortlich: Mohammed (T2-18, Vorschlag zur Abstimmung im Team)
def verbrauchssprung():
    """Eigener Prozess für den von Esper erkannten Verbrauchssprung (Stiehl 10 F. 39: Temperature Alert Process).
    Der Hauptprozess wird NICHT von Esper gestartet (T2-004, Runde 1): Er startet weiter über Prüftermin,
    Bestandsmeldung und Bestandsunterschreitung."""
    p = Process('T2_Verbrauchssprung', 'Verbrauchssprung',
                doc='Behandelt einen Verbrauchssprung, den das Modul eventing (Esper) über mehrere Bestandsereignisse erkannt '
                    'hat (Muster, Stiehl 10 F. 11 und 19). Aufbau wie der Temperature Alert Process (10 F. 39): '
                    'Nachrichten-Start, Regelaufgabe, XOR, Benutzeraufgaben, getrennte Enden. Esper startet bewusst NICHT '
                    'den Hauptprozess (T2-004); die Reaktion steht sichtbar in einem eigenen Prozess statt versteckt in '
                    'einer Ereigniskette (06 F. 29/30). Business Key PH-<Haushalt>:<Produkt>; "Laufenden Vorgang prüfen" '
                    'zählt nur Instanzen des Hauptprozesses.')
    Y = 230
    p.add('Start_Sprung', 'startEvent', 'Verbrauchssprung erkannt', 170, Y, ev='message', message='Msg_Verbrauchssprung',
          label='bottom', label_w=90, integration=True,
          doc='Esper legt den Sprung in die Queue Esper_Verbrauchssprung_Team2, Camel ruft POST /engine-rest/message auf '
              '(Stiehl 10 F. 36-38). Variablen: pflegehaushaltId, produktId, beobachteterVerbrauchProTag, annahmeProTag.')
    p.add('SB_Bewerten', 'businessRuleTask', 'Verbrauchssprung bewerten', 320, Y,
          decision='Verbrauchssprung', result='sprungErgebnis',
          doc='DMN "Verbrauchssprung" (T2_Verbrauchssprung.dmn, Verantwortlich: Mohammed): Faktor beobachtet / Annahme. '
              'Ab 1,5-fach DEUTLICH, ab 2-fach STARK (Projektannahmen). Die Engine wertet die Tabelle selbst aus (decisionRef).',
          listeners=[("${execution.setVariable('sprungStufe', sprungErgebnis.sprungStufe)}", 'end'),
                     ("${execution.setVariable('sprungBegruendung', sprungErgebnis.sprungBegruendung)}", 'end')])
    p.add('GW_Stufe', 'exclusiveGateway', 'Wie stark ist der Sprung?', 470, Y, label=(392, Y + 28, 76), label_w=76,
          doc='Entscheidet auf den Daten der DMN (sprungStufe), Stiehl Punkt 8.')
    form = [('pflegehaushaltId', 'Pflegehaushalt', 'string', {'readonly': True}),
            ('produktId', 'Produkt', 'string', {'readonly': True}),
            ('sprungBegruendung', 'Anlass', 'string', {'readonly': True}),
            ('pruefnotiz', 'Ergebnis der Prüfung', 'string', {'required': True})]
    p.add('UT_Profil', 'userTask', 'Versorgungsprofil prüfen', 640, Y, group='pruefstelle', form=form,
          doc='Prüfstelle von Team 2: Passt die Verbrauchsannahme im Versorgungsprofil noch? Eine neue Annahme wirkt ab dem '
              'nächsten Prüftermin des Hauptprozesses.')
    p.add('UT_Rueckfrage', 'userTask', 'Beim Pflegehaushalt nachfragen', 640, Y + 120, group='pruefstelle', form=form,
          doc='Doppelter Verbrauch oder mehr: zuerst klären, ob eine Fehlmeldung vorliegt oder sich der Pflegebedarf '
              'geändert hat. Danach passt die Prüfstelle das Versorgungsprofil bei Bedarf an.')
    p.add('End_Geprueft', 'endEvent', 'Versorgungsprofil geprüft', 820, Y, label='bottom', label_w=80)
    p.add('End_Rueckfrage', 'endEvent', 'Rückfrage erledigt', 820, Y + 120, label='bottom', label_w=80)
    p.flow('F01', 'Start_Sprung', 'SB_Bewerten')
    p.flow('F02', 'SB_Bewerten', 'GW_Stufe')
    p.flow('F03', 'GW_Stufe', 'UT_Profil', name='Deutlich', cond="${sprungStufe == 'DEUTLICH'}", label=(500, Y - 22, 60))
    p.flow('F04', 'GW_Stufe', 'UT_Rueckfrage', 'bottom', 'left', name='Stark', cond="${sprungStufe == 'STARK'}",
           label=(500, Y + 98, 40))
    p.flow('F05', 'UT_Profil', 'End_Geprueft')
    p.flow('F06', 'UT_Rueckfrage', 'End_Rueckfrage')
    c = Collab('Collab_T2_Verbrauchssprung')
    c.participant('P_Eventing', 'Eventing (Esper, Team 2)', 60, 40, 860, 60)
    c.participant('P_Verbrauchssprung', 'Verbrauchssprung - ' + T2, 60, 140, 860, 300, process=p.id)
    c.msg('M01', 'Verbrauchssprung', 'P_Eventing', 'Start_Sprung', [(170, 100), (170, 212)], (176, 112, 90))
    build(f'{OUT}/T2_Verbrauchssprung.bpmn', c, [p], [('Msg_Verbrauchssprung', 'Esper_Verbrauchssprung_Team2')],
          'Verantwortlich: Mohammed (T2-18, Vorschlag; erzeugt mit dem Generator von Saifudin Mohammadi).')


if __name__ == '__main__':
    verbrauchssprung()
