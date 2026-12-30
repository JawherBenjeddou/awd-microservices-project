package com.autoworld.spareparts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "pieces")
public class Piece {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String reference;

    @Column(nullable = false, length = 140)
    private String nom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CategoriePiece categorie;

    @Column(nullable = false, length = 100)
    private String fabricant;

    @OneToMany(mappedBy = "piece")
    @OrderBy("id")
    private List<Compatibilite> compatibilites = new ArrayList<>();

    protected Piece() {
    }

    public Long id() {
        return id;
    }

    public String reference() {
        return reference;
    }

    public String nom() {
        return nom;
    }

    public CategoriePiece categorie() {
        return categorie;
    }

    public String fabricant() {
        return fabricant;
    }

    public List<Compatibilite> compatibilites() {
        return compatibilites;
    }
}
