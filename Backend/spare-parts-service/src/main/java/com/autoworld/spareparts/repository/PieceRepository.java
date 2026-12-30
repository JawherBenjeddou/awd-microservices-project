package com.autoworld.spareparts.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.autoworld.spareparts.domain.Piece;

public interface PieceRepository extends JpaRepository<Piece, Long> {

    @Query("""
        select p from Piece p
        where (:terme is null or locate(lower(:terme), lower(p.reference)) > 0
                             or locate(lower(:terme), lower(p.nom)) > 0)
          and (:reference is null or lower(p.reference) = lower(:reference))
          and (:marque is null or exists (
               select c.id from Compatibilite c
               where c.piece = p and lower(c.marque) = lower(:marque)
                 and lower(c.modele) = lower(:modele)
                 and (:annee is null or :annee between c.anneeDebut and c.anneeFin)))
        order by p.id
        """)
    List<Piece> rechercher(@Param("terme") String terme, @Param("reference") String reference,
                          @Param("marque") String marque, @Param("modele") String modele,
                          @Param("annee") Integer annee);
}
