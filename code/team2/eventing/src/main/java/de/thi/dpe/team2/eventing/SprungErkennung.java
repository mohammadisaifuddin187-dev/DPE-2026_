// Verantwortlich: Mohammed
package de.thi.dpe.team2.eventing;

import com.espertech.esper.common.client.EPCompiled;
import com.espertech.esper.common.client.configuration.Configuration;
import com.espertech.esper.common.client.util.EventTypeBusModifier;
import com.espertech.esper.common.client.util.NameAccessModifier;
import com.espertech.esper.compiler.client.CompilerArguments;
import com.espertech.esper.compiler.client.EPCompilerProvider;
import com.espertech.esper.runtime.client.EPRuntime;
import com.espertech.esper.runtime.client.EPRuntimeProvider;
import java.util.UUID;

/**
 * Esper-Hauptprogramm (Deck 10 Folie 37): Ereignisklasse anmelden, Regel anlegen, Subscriber setzen.
 * Die Folie nutzt Esper 7.1 (nur bis JDK 15, Folie 40). Esper 8 trennt Compiler und Laufzeit:
 * EPServiceProviderManager -> EPRuntimeProvider, createEPL -> compile + deploy.
 */
public class SprungErkennung implements AutoCloseable {

    private final EPRuntime runtime;

    public SprungErkennung(VerbrauchssprungSubscriber subscriber) {
        try {
            Configuration konfiguration = new Configuration();
            konfiguration.getCommon().addEventType(BestandEvent.class);
            // In Esper 8 für öffentliche Ereignisse und Subscriber nötig
            konfiguration.getCompiler().getByteCode().setAccessModifierEventType(NameAccessModifier.PUBLIC);
            konfiguration.getCompiler().getByteCode().setBusModifierEventType(EventTypeBusModifier.BUS);
            konfiguration.getCompiler().getByteCode().setAllowSubscriber(true);

            EPCompiled regel = EPCompilerProvider.getCompiler()
                    .compile(subscriber.getStatement(), new CompilerArguments(konfiguration));
            runtime = EPRuntimeProvider.getRuntime("team2-" + UUID.randomUUID(), konfiguration);
            runtime.getDeploymentService().deploy(regel).getStatements()[0].setSubscriber(subscriber);
        } catch (Exception e) {
            throw new IllegalStateException("Esper-Regel konnte nicht geladen werden: " + e.getMessage(), e);
        }
    }

    public void sendEvent(BestandEvent ereignis) {
        runtime.getEventService().sendEventBean(ereignis, "BestandEvent");
    }

    @Override
    public void close() {
        runtime.destroy();
    }
}
