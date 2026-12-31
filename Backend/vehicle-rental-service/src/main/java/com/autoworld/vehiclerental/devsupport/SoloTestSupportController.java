package com.autoworld.vehiclerental.devsupport;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.autoworld.vehiclerental.client.PaymentRefundResponse;
import com.autoworld.vehiclerental.client.PaymentRequest;
import com.autoworld.vehiclerental.client.PaymentResponse;
import com.autoworld.vehiclerental.client.PaymentStatusResponse;
import com.autoworld.vehiclerental.client.ProfessionalProfileResponse;
import com.autoworld.vehiclerental.client.VerificationStatusResponse;
import com.autoworld.vehiclerental.dto.ReservationResponse;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.exception.ResourceNotFoundException;
import com.autoworld.vehiclerental.mapper.LocationMapper;
import com.autoworld.vehiclerental.messaging.DamageReportedEvent;
import com.autoworld.vehiclerental.service.ReservationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.PostConstruct;

@RestController
@Profile("solo-test")
@Tag(name = "Simulation solo (profil solo-test)")
public class SoloTestSupportController {

	private static final Long AGENCE_TEST_ID = 12345L;

	private final ReservationService reservationService;
	private final LocationMapper mapper;
	private final SoloTestDamageReportedPublisher damagePublisher;
	private final AtomicLong nextPaymentId = new AtomicLong(900000L);
	private final ConcurrentMap<Long, Boolean> agencyVerification = new ConcurrentHashMap<>();
	private final ConcurrentMap<Long, LocalPayment> payments = new ConcurrentHashMap<>();

	public SoloTestSupportController(ReservationService reservationService, LocationMapper mapper,
			SoloTestDamageReportedPublisher damagePublisher) {
		this.reservationService = reservationService;
		this.mapper = mapper;
		this.damagePublisher = damagePublisher;
	}

	@PostConstruct
	void initializeTestAgency() {
		agencyVerification.put(AGENCE_TEST_ID, true);
	}

	@GetMapping("/api/pros/{id}/verified")
	@Operation(summary = "Simulation MS5 : vérifier une agence (solo-test)")
	public VerificationStatusResponse statutAgence(@PathVariable Long id) {
		boolean verified = verifierAgence(id);
		return new VerificationStatusResponse(id, verified, verified ? "VERIFIE" : "EN_ATTENTE",
				"AGENCE_LOCATION", "Agence de démonstration");
	}

	public Boolean verifierAgence(Long id) {
		return agencyVerification.getOrDefault(id, false);
	}

	@GetMapping("/api/pros/{id}")
	@Operation(summary = "Simulation MS5 : consulter une agence (solo-test)")
	public ProfessionalProfileResponse profilAgence(@PathVariable Long id) {
		return new ProfessionalProfileResponse(id, "Agence de démonstration", "Tunis",
				agencyVerification.getOrDefault(id, false));
	}

	@PutMapping("/api/test-support/agencies/{id}/verification")
	@Operation(summary = "Configurer la vérification simulée d'une agence")
	public ProfessionalProfileResponse configurerVerificationAgence(@PathVariable Long id,
			@RequestParam boolean verified) {
		agencyVerification.put(id, verified);
		return profilAgence(id);
	}

	@PostMapping("/api/payments")
	@Operation(summary = "Simulation MS6 : créer un paiement (solo-test)")
	public PaymentResponse initierPaiement(@RequestBody PaymentRequest request) {
		long paymentId = nextPaymentId.incrementAndGet();
		payments.put(paymentId, new LocalPayment(request, "PENDING"));
		return new PaymentResponse(paymentId);
	}

	@GetMapping("/api/payments/{id}")
	@Operation(summary = "Simulation MS6 : consulter un paiement (solo-test)")
	public PaymentStatusResponse statutPaiement(@PathVariable Long id) {
		LocalPayment payment = trouverPaiement(id);
		return new PaymentStatusResponse(id, payment.status(),
				payment.request().montantLocation().add(payment.request().caution()),
				payment.request().caution(), null, null);
	}

	@PostMapping("/api/payments/{id}/refund")
	@Operation(summary = "Simulation MS6 : rembourser un paiement (solo-test)")
	public PaymentRefundResponse rembourserPaiement(@PathVariable Long id) {
		LocalPayment payment = trouverPaiement(id);
		payments.put(id, new LocalPayment(payment.request(), "REFUNDED"));
		return new PaymentRefundResponse(id, "REFUNDED");
	}

	@PostMapping("/api/test-support/payments/{id}/complete")
	@Operation(summary = "Simuler la confirmation de paiement d'une réservation")
	@Transactional
	public ReservationResponse confirmerPaiement(@PathVariable Long id) {
		LocalPayment payment = trouverPaiement(id);
		Reservation reservation = reservationService.confirmerPaiement(
				payment.request().reservationId(), id);
		payments.put(id, new LocalPayment(payment.request(), "COMPLETED"));
		return mapper.versReponse(reservation);
	}

	@GetMapping("/api/test-support/events/damages")
	@Operation(summary = "Consulter les événements de dommages capturés localement")
	public List<DamageReportedEvent> evenementsDommages() {
		return damagePublisher.evenements();
	}

	private LocalPayment trouverPaiement(Long id) {
		LocalPayment payment = payments.get(id);
		if (payment == null) {
			throw new ResourceNotFoundException("Paiement simulé " + id + " introuvable");
		}
		return payment;
	}

	private record LocalPayment(PaymentRequest request, String status) {
	}
}
