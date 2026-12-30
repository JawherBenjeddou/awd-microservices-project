package tn.esprit.autoworld.vehiclesales.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "annonce_vente")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnnonceVente {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** Seller profile id in MS5 (profiles). External reference: no foreign key. */
	@Schema(description = "Seller profile id in MS5 (1, 2 or 3 exist)", example = "2")
	@NotNull
	@Positive
	@Column(nullable = false)
	private Long vendeurId;

	@Schema(example = "Renault Clio 5 - tres bon etat")
	@NotBlank
	@Size(max = 150)
	@Column(nullable = false, length = 150)
	private String titre;

	@Schema(example = "Premiere main")
	@Size(max = 2000)
	@Column(length = 2000)
	private String description;

	@Schema(example = "48500")
	@NotNull
	@Positive
	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal prix;

	@Column(nullable = false)
	private boolean negociable;

	/** Optional in a request: BROUILLON when missing. */
	@Schema(description = "PUBLIEE = open to offers", example = "PUBLIEE")
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private StatutAnnonce statut;

	/**
	 * True once the moderation of MS6 has removed the listing ("ListingRemoved"). Its seller can
	 * still delete it, not edit it or put it back on the market. Null on a listing never moderated.
	 */
	@Schema(description = "true once the moderation has removed the listing", accessMode = Schema.AccessMode.READ_ONLY)
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	private Boolean retireeParModeration;

	/** Set by the server when the listing is created. */
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	@Column(nullable = false, updatable = false)
	private LocalDateTime dateCreation;

	@NotNull
	@Valid
	@OneToOne(cascade = CascadeType.ALL, orphanRemoval = true, optional = false)
	@JoinColumn(name = "vehicule_id", nullable = false, unique = true)
	private Vehicule vehicule;

	/** Shown in responses, ignored in requests. */
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	@OneToMany(mappedBy = "annonce", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("ordre ASC")
	@Builder.Default
	private List<PhotoVehicule> photos = new ArrayList<>();

	// REMOVE: offers and favorites must disappear with the listing,
	// otherwise DELETE fails on their foreign key.
	@OneToMany(mappedBy = "annonce", cascade = CascadeType.REMOVE)
	@JsonIgnore
	@Builder.Default
	private List<OffreAchat> offres = new ArrayList<>();

	@OneToMany(mappedBy = "annonce", cascade = CascadeType.REMOVE)
	@JsonIgnore
	@Builder.Default
	private List<Favori> favoris = new ArrayList<>();

	@PrePersist
	void onCreate() {
		if (dateCreation == null) {
			dateCreation = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
		}
		if (statut == null) {
			statut = StatutAnnonce.BROUILLON;
		}
	}
}
