package com.autoworld.spareparts.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.autoworld.spareparts.domain.CommandePieces;
import com.autoworld.spareparts.domain.StatutCommande;

public interface CommandePiecesRepository extends JpaRepository<CommandePieces, Long> {

    List<CommandePieces> findByAcheteurIdOrderByDateCommandeDescIdDesc(long acheteurId);

    List<CommandePieces> findAllByOrderByDateCommandeDescIdDesc();

    List<CommandePieces> findByStatutOrderByDateCommandeDescIdDesc(StatutCommande statut);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CommandePieces c where c.id = :id")
    Optional<CommandePieces> trouverPourExpedition(@Param("id") long id);
}
