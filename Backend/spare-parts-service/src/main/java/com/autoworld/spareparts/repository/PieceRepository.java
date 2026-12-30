package com.autoworld.spareparts.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.autoworld.spareparts.domain.Piece;

public interface PieceRepository extends JpaRepository<Piece, Long> {

    /**
     * Un critère absent vaut « '' » (texte) ou 0 (année), jamais null : PostgreSQL ne sait pas typer un
     * paramètre null passé à lower(), alors que H2 l'accepte.
     */
    @Query("""
        select p from Piece p
        where (:terme = '' or locate(lower(:terme), lower(p.reference)) > 0
                           or locate(lower(:terme), lower(p.nom)) > 0)
          and (:reference = '' or lower(p.reference) = lower(:reference))
          and (:marque = '' or exists (
               select c.id from Compatibilite c
               where c.piece = p and (c.marque = '*' or lower(c.marque) = lower(:marque))
                 and (c.modele = '*' or lower(c.modele) = lower(:modele))
                 and (:annee = 0 or :annee between c.anneeDebut and c.anneeFin)))
        order by p.id
        """)
    List<Piece> rechercher(@Param("terme") String terme, @Param("reference") String reference,
                          @Param("marque") String marque, @Param("modele") String modele,
                          @Param("annee") int annee);

    /** Contrat MS3 : pièces compatibles avec un véhicule. Modèle « * » ou année 0 : critère ignoré. */
    @Query("""
        select p from Piece p
        where exists (
            select c.id from Compatibilite c
            where c.piece = p and (c.marque = '*' or lower(c.marque) = lower(:marque))
              and (:modele = '*' or c.modele = '*' or lower(c.modele) = lower(:modele))
              and (:annee = 0 or :annee between c.anneeDebut and c.anneeFin))
        order by p.id
        """)
    List<Piece> compatibles(@Param("marque") String marque, @Param("modele") String modele,
                            @Param("annee") int annee);
}
