// Verantwortlich: Erion Kelmendi
package de.thi.dpe.team2.datenmodell;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

/** Panache im Repository-Stil: die Entity erbt nicht von PanacheEntity, der Zugriff liegt hier. */
@ApplicationScoped
public class PflegehaushaltRepository implements PanacheRepositoryBase<Pflegehaushalt, String> {
}
