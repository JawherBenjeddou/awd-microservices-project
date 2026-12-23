package com.autoworld.vehiclerental.devsupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.autoworld.vehiclerental.client.PaymentRequest;
import com.autoworld.vehiclerental.dto.ReservationResponse;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;
import com.autoworld.vehiclerental.mapper.LocationMapper;
import com.autoworld.vehiclerental.service.ReservationService;

class SoloTestSupportControllerTests {

	private ReservationService reservationService;
	private LocationMapper mapper;
	private SoloTestSupportController controller;

	@BeforeEach
	void setUp() {
		reservationService = mock(ReservationService.class);
		mapper = mock(LocationMapper.class);
		controller = new SoloTestSupportController(reservationService, mapper,
				new SoloTestDamageReportedPublisher());
		controller.initializeTestAgency();
	}

	@Test
	void providesOneVerifiedAgencyAndAllowsChangingMockVerification() {
		assertTrue(controller.verifierAgence(12345L));
		assertFalse(controller.verifierAgence(999L));

		controller.configurerVerificationAgence(999L, false);

		assertFalse(controller.verifierAgence(999L));
	}

	@Test
	void mockPaymentCanConfirmItsAssociatedReservation() {
		Reservation reservation = new Reservation();
		ReservationResponse response = new ReservationResponse(17L, 2L, "client-test",
				LocalDate.parse("2026-12-20"), LocalDate.parse("2026-12-22"),
				new BigDecimal("120.00"), 900001L, StatutReservation.CONFIRMEE, null, List.of());
		when(reservationService.confirmerPaiement(17L, 900001L)).thenReturn(reservation);
		when(mapper.versReponse(reservation)).thenReturn(response);

		var payment = controller.initierPaiement(
				new PaymentRequest(17L, "client-test", new BigDecimal("120.00"),
						new BigDecimal("500.00"), "Test location"));
		var confirmed = controller.confirmerPaiement(payment.paiementId());

		assertEquals(900001L, payment.paiementId());
		assertEquals(17L, confirmed.id());
		assertEquals("COMPLETED", controller.statutPaiement(payment.paiementId()).statut());
		verify(reservationService).confirmerPaiement(17L, payment.paiementId());
	}

	@Test
	void capturesDamageEventsLocallyInsteadOfRequiringRabbitMq() {
		var event = new com.autoworld.vehiclerental.messaging.DamageReportedEvent(
				1L, 2L, 3L, "client-test", "rayure", null, java.time.Instant.now());
		var publisher = new SoloTestDamageReportedPublisher();

		publisher.publier(event);

		assertEquals(List.of(event), publisher.evenements());
	}
}
