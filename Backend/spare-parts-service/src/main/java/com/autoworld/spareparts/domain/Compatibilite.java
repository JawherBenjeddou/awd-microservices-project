package com.autoworld.spareparts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Check;

@Entity
@Check(constraints = "annee_debut <= annee_fin")
@Table(name = "compatibilites")
public class Compatibilite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Piece piece;

    @Column(nullable = false, length = 80)
    private String marque;

    @Column(nullable = false, length = 80)
    private String modele;

    @Column(nullable = false)
    private int anneeDebut;

    @Column(nullable = false)
    private int anneeFin;

    public static final String TOUS = "*";

    protected Compatibilite() {
    }

    public Long id() {
        return id;
    }

    public String marque() {
        return marque;
    }

    public String modele() {
        return modele;
    }

    public int anneeDebut() {
        return anneeDebut;
    }

    public int anneeFin() {
        return anneeFin;
    }

    /** « * » désigne toutes les marques ou tous les modèles : consommables universels. */
    public boolean couvre(String marque, String modele, int annee) {
        return (TOUS.equals(this.marque) || this.marque.equalsIgnoreCase(marque))
                && (TOUS.equals(this.modele) || this.modele.equalsIgnoreCase(modele))
                && annee >= anneeDebut && annee <= anneeFin;
    }
}
