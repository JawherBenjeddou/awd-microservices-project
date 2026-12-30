package com.autoworld.spareparts.repository;

import java.util.List;
import java.util.Collection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import com.autoworld.spareparts.domain.OffrePiece;

public interface OffrePieceRepository extends JpaRepository<OffrePiece, Long> {

    List<OffrePiece> findByPiece_IdOrderByPrixAscIdAsc(Long pieceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OffrePiece o where o.id in :ids order by o.id")
    List<OffrePiece> verrouiller(@Param("ids") Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OffrePiece o where o.listingId = :listingId order by o.id")
    List<OffrePiece> trouverParAnnonce(@Param("listingId") long listingId);
}
