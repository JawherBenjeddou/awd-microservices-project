package tn.esprit.autoworld.vehiclesales.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "vehicule")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Vehicule {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Schema(example = "Renault")
	@NotBlank
	@Size(max = 60)
	@Column(nullable = false, length = 60)
	private String marque;

	@Schema(example = "Clio 5")
	@NotBlank
	@Size(max = 60)
	@Column(nullable = false, length = 60)
	private String modele;

	@Schema(example = "2020")
	@NotNull
	@Min(1900)
	@Max(2100)
	@Column(nullable = false)
	private Integer annee;

	@Schema(example = "61000")
	@NotNull
	@PositiveOrZero
	@Column(nullable = false)
	private Integer kilometrage;

	@NotNull
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Carburant carburant;

	/**
	 * License plate, e.g. "123 TU 4567". Optional. When present, the repair history is looked up
	 * in MS3 by plate; otherwise by brand, model and year.
	 */
	@Size(max = 20)
	@Column(length = 20)
	private String immatriculation;
}
