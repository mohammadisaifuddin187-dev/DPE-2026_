// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.datenmodell;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class ProduktRepository implements PanacheRepositoryBase<Produkt, String> {
}
