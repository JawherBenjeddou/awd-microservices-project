package com.autoworld.spareparts.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.autoworld.spareparts.domain.OffrePiece;

public interface OffrePieceRepository extends JpaRepository<OffrePiece, Long> {

    List<OffrePiece> findByPiece_IdOrderByPrixAscIdAsc(Long pieceId);
}
