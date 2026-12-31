package com.autoworld.vehiclerental.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;
import com.autoworld.vehiclerental.entity.Tarif;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.exception.ConflictException;
import com.autoworld.vehiclerental.messaging.DamageReportedPublisher;
import com.autoworld.vehiclerental.repository.ReservationRepository;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;

class ReservationServiceTests {

	private static final LocalDate JOUR_1 = LocalDate.now().plusDays(30);

	private ReservationRepository reservationRepository;
	private VehiculeLocationRepository vehiculeRepository;
	private PaymentInitiationService paymentInitiationService;
	private VerificationAgenceService verificationAgenceService;
	private ReservationService service;

	@BeforeEach
	void setUp() {
		reservationRepository = mock(ReservationRepository.class);
		vehiculeRepository = mock(VehiculeLocationRepository.class);
		paymentInitiationService = mock(PaymentInitiationService.class);
		verificationAgenceService = mock(VerificationAgenceService.class);
		service = new ReservationService(reservationRepository, vehiculeRepository,
				paymentInitiationService, mock(DamageReportedPublisher.class), verificationAgenceService);
	}

	@Test
	void calculatesWholeWeeksAndRemainingDays() {
		VehiculeLocation vehicule = vehiculeAvecTarif();
		when(vehiculeRepository.verrouillerPourReservation(7L)).thenReturn(Optional.of(vehicule));
		when(reservationRepository.save(any(Reservation.class))).thenAnswer(invocation -> invocation.getArgument(0));

		Reservation reservation = service.reserver(7L, "client-1",
				JOUR_1.plusDays(0), JOUR_1.plusDays(9));

		assertEquals(new BigDecimal("350.00"), reservation.getMontantTotal());
		assertEquals(StatutReservation.EN_ATTENTE_PAIEMENT, reservation.getStatut());
	}

	@Test
	void refusesDatesOccupiedByAnActiveReservation() {
		VehiculeLocation vehicule = vehiculeAvecTarif();
		Reservation existante = new Reservation();
		existante.setDateDebut(JOUR_1.plusDays(2));
		existante.setDateFin(JOUR_1.plusDays(4));
		existante.setStatut(StatutReservation.CONFIRMEE);
		vehicule.getReservations().add(existante);
		when(vehiculeRepository.verrouillerPourReservation(7L)).thenReturn(Optional.of(vehicule));

		assertThrows(ConflictException.class, () -> service.reserver(7L, "client-2",
				JOUR_1.plusDays(3), JOUR_1.plusDays(5)));
	}

	@Test
	void allowsReservationsThatStartOnThePreviousRentalEndDate() {
		VehiculeLocation vehicule = vehiculeAvecTarif();
		Reservation existante = new Reservation();
		existante.setDateDebut(JOUR_1.plusDays(2));
		existante.setDateFin(JOUR_1.plusDays(4));
		existante.setStatut(StatutReservation.CONFIRMEE);
		vehicule.getReservations().add(existante);
		when(vehiculeRepository.verrouillerPourReservation(7L)).thenReturn(Optional.of(vehicule));
		when(reservationRepository.save(any(Reservation.class))).thenAnswer(invocation -> invocation.getArgument(0));

		Reservation suivante = service.reserver(7L, "client-2",
				JOUR_1.plusDays(4), JOUR_1.plusDays(6));

		assertEquals(StatutReservation.EN_ATTENTE_PAIEMENT, suivante.getStatut());
	}

	@Test
	void acceptanceRequiresCompletedPaymentAndRefusalCancels() {
		Reservation reservation = new Reservation();
		reservation.setStatut(StatutReservation.EN_ATTENTE_PAIEMENT);
		when(reservationRepository.findById(11L)).thenReturn(Optional.of(reservation));

		assertThrows(ConflictException.class, () -> service.decider(11L, DecisionReservation.ACCEPTER));
		reservation.setPaiementComplete(true);
		assertEquals(StatutReservation.CONFIRMEE,
				service.decider(11L, DecisionReservation.ACCEPTER).getStatut());

		reservation.setStatut(StatutReservation.EN_ATTENTE_PAIEMENT);
		assertEquals(StatutReservation.ANNULEE,
				service.decider(11L, DecisionReservation.REFUSER).getStatut());
	}

	@Test
	void paymentCompletionConfirmsAndCanBeAcknowledgedByTheDecisionEndpoint() {
		Reservation reservation = new Reservation();
		reservation.setStatut(StatutReservation.EN_ATTENTE_PAIEMENT);
		reservation.setPaiementId(71L);
		when(reservationRepository.findById(13L)).thenReturn(Optional.of(reservation));

		assertEquals(StatutReservation.CONFIRMEE, service.confirmerPaiement(13L, 71L).getStatut());
		assertEquals(StatutReservation.CONFIRMEE,
				service.decider(13L, DecisionReservation.ACCEPTER).getStatut());
		assertEquals(71L, service.confirmerPaiement(13L, 71L).getPaiementId());
	}

	@Test
	void rejectsPaymentCompletionForAnotherPaymentId() {
		Reservation reservation = new Reservation();
		reservation.setStatut(StatutReservation.EN_ATTENTE_PAIEMENT);
		reservation.setPaiementId(71L);
		when(reservationRepository.findById(13L)).thenReturn(Optional.of(reservation));

		assertThrows(ConflictException.class, () -> service.confirmerPaiement(13L, 72L));
		assertEquals(StatutReservation.EN_ATTENTE_PAIEMENT, reservation.getStatut());
		assertFalse(reservation.isPaiementComplete());
	}

	@Test
	void checkinAndCheckoutApplyTheRequiredStatusTransitions() {
		Reservation reservation = new Reservation();
		reservation.setStatut(StatutReservation.CONFIRMEE);
		reservation.setVehicule(vehiculeAvecTarif());
		reservation.setDateDebut(LocalDate.now());
		when(reservationRepository.findById(12L)).thenReturn(Optional.of(reservation));

		service.checkin(12L, 12000, 80, null, null);
		assertEquals(StatutReservation.EN_COURS, reservation.getStatut());
		assertTrue(reservation.getContrat().isSigne());
		assertThrows(ConflictException.class, () -> service.checkin(12L, 12001, 80, null, null));

		assertThrows(IllegalArgumentException.class, () -> service.checkout(12L, 11999, 70, null, null));
		assertEquals(StatutReservation.EN_COURS, reservation.getStatut());

		service.checkout(12L, 12100, 70, null, null);
		assertEquals(StatutReservation.TERMINEE, reservation.getStatut());
	}

	@Test
	void refusesPastDatesAndSuspendedAgencies() {
		VehiculeLocation vehicule = vehiculeAvecTarif();
		vehicule.setAgenceId(3L);
		when(vehiculeRepository.verrouillerPourReservation(7L)).thenReturn(Optional.of(vehicule));

		assertThrows(IllegalArgumentException.class, () -> service.reserver(7L, "client-1",
				LocalDate.now().minusDays(1), LocalDate.now().plusDays(2)));

		when(verificationAgenceService.estSuspendue(3L)).thenReturn(true);
		assertThrows(ConflictException.class,
				() -> service.reserver(7L, "client-1", JOUR_1, JOUR_1.plusDays(2)));
	}

	@Test
	void theVehicleIsNotHandedOverBeforeTheStartDate() {
		Reservation reservation = new Reservation();
		reservation.setStatut(StatutReservation.CONFIRMEE);
		reservation.setDateDebut(LocalDate.now().plusDays(1));
		when(reservationRepository.findById(12L)).thenReturn(Optional.of(reservation));

		assertThrows(ConflictException.class, () -> service.checkin(12L, 12000, 80, null, null));
		assertEquals(StatutReservation.CONFIRMEE, reservation.getStatut());
	}

	private VehiculeLocation vehiculeAvecTarif() {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setActif(true);
		vehicule.setTarif(new Tarif(new BigDecimal("50.00"), new BigDecimal("250.00"),
				new BigDecimal("500.00"), 200));
		return vehicule;
	}
}
