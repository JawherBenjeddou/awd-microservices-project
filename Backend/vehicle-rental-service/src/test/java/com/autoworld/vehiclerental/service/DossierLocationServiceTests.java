package com.autoworld.vehiclerental.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.autoworld.vehiclerental.dto.ProchaineEtape;
import com.autoworld.vehiclerental.entity.CategorieLocation;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;
import com.autoworld.vehiclerental.entity.Tarif;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.exception.ConflictException;
import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.repository.ReservationRepository;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Fonctions MS2 qui combinent MS5 et MS6, et effets de la suspension d'une agence. Les appels OpenFeign
 * sont reels : un serveur HTTP local tient le role de MS5 et de MS6.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:rental_dossier;MODE=MySQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class DossierLocationServiceTests {

	private static final AtomicLong SEQUENCE = new AtomicLong(9000);
	/** Agences suspendues dans MS5. */
	private static final Set<Long> SUSPENDUES = ConcurrentHashMap.newKeySet();
	/** Statut des paiements dans MS6. */
	private static final Map<Long, String> PAIEMENTS = new ConcurrentHashMap<>();
	private static final List<String> APPELS = new CopyOnWriteArrayList<>();
	private static volatile boolean ms5EnPanne;
	private static volatile boolean ms6EnPanne;
	private static final HttpServer PLATEFORME = demarrer();
	private static final LocalDate DEBUT = LocalDate.now().plusDays(20);

	@Autowired
	private DossierLocationService dossierService;
	@Autowired
	private ReservationService reservationService;
	@Autowired
	private VehiculeLocationService vehiculeService;
	@Autowired
	private VerificationAgenceService verificationService;
	@Autowired
	private VehiculeLocationRepository vehiculeRepository;
	@Autowired
	private ReservationRepository reservationRepository;

	@DynamicPropertySource
	static void pointerVersLaPlateforme(DynamicPropertyRegistry registry) {
		String url = "http://localhost:" + PLATEFORME.getAddress().getPort();
		registry.add("autoworld.services.profiles.url", () -> url);
		registry.add("autoworld.services.payments.url", () -> url);
	}

	@AfterAll
	static void arreter() {
		PLATEFORME.stop(0);
	}

	@BeforeEach
	void ms5AndMs6AreUp() {
		ms5EnPanne = false;
		ms6EnPanne = false;
		APPELS.clear();
	}

	@Test
	void theFileCombinesMs5AndMs6AndNamesTheNextStep() {
		VehiculeLocation vehicule = vehicule(100);
		Reservation reservation = reserver(vehicule);

		var dossier = dossierService.consulter(reservation.getId());
		assertEquals("AutoLoc Tunis", dossier.agence().nom());
		assertEquals("PENDING", dossier.paiement().statut());
		assertEquals(ProchaineEtape.PAYER, dossier.prochaineEtape());
		assertTrue(dossier.avertissements().isEmpty());

		PAIEMENTS.put(reservation.getPaiementId(), "COMPLETED");
		assertEquals(ProchaineEtape.ATTENDRE_CONFIRMATION,
				dossierService.consulter(reservation.getId()).prochaineEtape());
		reservationService.confirmerPaiement(reservation.getId(), reservation.getPaiementId());
		assertEquals(ProchaineEtape.RETIRER_LE_VEHICULE,
				dossierService.consulter(reservation.getId()).prochaineEtape());

		SUSPENDUES.add(vehicule.getAgenceId());
		assertEquals(ProchaineEtape.CHANGER_DE_VEHICULE,
				dossierService.consulter(reservation.getId()).prochaineEtape());
	}

	@Test
	void theFileStaysReadableWhenMs5AndMs6AreDown() {
		Reservation reservation = reserver(vehicule(100));
		ms5EnPanne = true;
		ms6EnPanne = true;

		var dossier = dossierService.consulter(reservation.getId());
		assertEquals(reservation.getId(), dossier.reservation().id());
		assertNull(dossier.agence());
		assertNull(dossier.paiement());
		assertEquals(2, dossier.avertissements().size());
	}

	@Test
	void changingTheVehicleChecksMs5ThenRefundsAndReopensThePaymentInMs6() {
		Reservation reservation = reserver(vehicule(100));
		Long ancienPaiement = reservation.getPaiementId();
		reservationService.confirmerPaiement(reservation.getId(), ancienPaiement);
		VehiculeLocation nouveau = vehicule(150);
		APPELS.clear();

		dossierService.changerVehicule(reservation.getId(), nouveau.getId());

		Reservation relue = reservationRepository.findById(reservation.getId()).orElseThrow();
		assertEquals(nouveau.getId(), relue.getVehicule().getId());
		assertEquals(0, new BigDecimal("450").compareTo(relue.getMontantTotal()));
		assertEquals(StatutReservation.EN_ATTENTE_PAIEMENT, relue.getStatut());
		assertFalse(relue.isPaiementComplete());
		assertNotEquals(ancienPaiement, relue.getPaiementId());
		assertEquals(List.of("GET /api/pros/" + nouveau.getAgenceId() + "/verified",
				"POST /api/payments/" + ancienPaiement + "/refund", "POST /api/payments"), APPELS);
		// La confirmation tardive de l'ancien paiement ne confirme pas la nouvelle location
		assertThrows(ConflictException.class,
				() -> reservationService.confirmerPaiement(reservation.getId(), ancienPaiement));
	}

	@Test
	void nothingChangesWhenTheAgencyIsNotVerifiedOrMs6IsDown() {
		VehiculeLocation initial = vehicule(100);
		Reservation reservation = reserver(initial);
		VehiculeLocation nouveau = vehicule(150);

		SUSPENDUES.add(nouveau.getAgenceId());
		assertThrows(ConflictException.class,
				() -> dossierService.changerVehicule(reservation.getId(), nouveau.getId()));
		assertEquals("PENDING", PAIEMENTS.get(reservation.getPaiementId()));

		SUSPENDUES.remove(nouveau.getAgenceId());
		ms6EnPanne = true;
		assertThrows(ServiceUnavailableException.class,
				() -> dossierService.changerVehicule(reservation.getId(), nouveau.getId()));

		Reservation relue = reservationRepository.findById(reservation.getId()).orElseThrow();
		assertEquals(initial.getId(), relue.getVehicule().getId());
		assertEquals(reservation.getPaiementId(), relue.getPaiementId());
	}

	@Test
	void aSuspendedAgencyLeavesTheSearchAndItsUnpaidBookingsAreCancelled() {
		VehiculeLocation vehicule = vehicule(100);
		Reservation nonPayee = reserver(vehicule);
		Reservation payee = reservationService.reserver(vehicule.getId(), "2", DEBUT.plusDays(10), DEBUT.plusDays(12));
		reservationService.confirmerPaiement(payee.getId(), payee.getPaiementId());
		assertTrue(proposeALaLocation(vehicule));

		verificationService.actualiserSiConnue(vehicule.getAgenceId(), false);

		assertFalse(proposeALaLocation(vehicule));
		assertEquals(StatutReservation.ANNULEE, statut(nonPayee));
		assertEquals(StatutReservation.CONFIRMEE, statut(payee));
		assertThrows(ConflictException.class, () -> reserver(vehicule));
		assertThrows(ConflictException.class, () -> vehiculeService.reactiver(vehicule.getId()));

		verificationService.actualiserSiConnue(vehicule.getAgenceId(), true);
		assertTrue(proposeALaLocation(vehicule));
	}

	@Test
	void aVehicleWithBookingsCannotBeErased() {
		VehiculeLocation reserve = vehicule(100);
		Reservation reservation = reserver(reserve);
		assertThrows(ConflictException.class, () -> vehiculeService.supprimerDefinitivement(reserve.getId()));
		assertTrue(reservationRepository.findById(reservation.getId()).isPresent());

		VehiculeLocation libre = vehicule(100);
		vehiculeService.supprimerDefinitivement(libre.getId());
		assertTrue(vehiculeRepository.findById(libre.getId()).isEmpty());
	}

	private boolean proposeALaLocation(VehiculeLocation vehicule) {
		return vehiculeService.rechercher("Tunis", DEBUT.plusDays(30), DEBUT.plusDays(32), null).stream()
				.anyMatch(v -> v.getId().equals(vehicule.getId()));
	}

	private StatutReservation statut(Reservation reservation) {
		return reservationRepository.findById(reservation.getId()).orElseThrow().getStatut();
	}

	private Reservation reserver(VehiculeLocation vehicule) {
		return reservationService.reserver(vehicule.getId(), "2", DEBUT, DEBUT.plusDays(3));
	}

	private static HttpServer demarrer() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.setExecutor(Executors.newFixedThreadPool(4));
			server.createContext("/api/", DossierLocationServiceTests::repondre);
			server.start();
			return server;
		}
		catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private static void repondre(HttpExchange exchange) throws IOException {
		String path = exchange.getRequestURI().getPath();
		APPELS.add(exchange.getRequestMethod() + " " + path);
		String[] parts = path.split("/");
		boolean ms5 = path.startsWith("/api/pros/");
		int status = 200;
		String body;
		if (ms5 ? ms5EnPanne : ms6EnPanne) {
			status = 500;
			body = "{}";
		}
		else if (ms5) {
			boolean verifiee = !SUSPENDUES.contains(Long.valueOf(parts[3]));
			String statut = verifiee ? "VERIFIE" : "SUSPENDU";
			body = path.endsWith("/verified")
					? "{\"proId\":" + parts[3] + ",\"verified\":" + verifiee + ",\"statut\":\"" + statut
							+ "\",\"type\":\"AGENCE_LOCATION\",\"raisonSociale\":\"AutoLoc Tunis\"}"
					: "{\"id\":" + parts[3] + ",\"raisonSociale\":\"AutoLoc Tunis\",\"ville\":\"Tunis\",\"statut\":\""
							+ statut + "\",\"horaires\":[]}";
		}
		else if (path.equals("/api/payments")) {
			long id = SEQUENCE.incrementAndGet();
			PAIEMENTS.put(id, "PENDING");
			status = 201;
			body = "{\"paiementId\":" + id + "}";
		}
		else {
			Long id = Long.valueOf(parts[3]);
			if (path.endsWith("/refund")) {
				PAIEMENTS.compute(id, (cle, statut) -> "COMPLETED".equals(statut) ? "REFUNDED" : "CANCELLED");
			}
			body = "{\"paiementId\":" + id + ",\"reservationId\":1,\"total\":800,\"caution\":500,"
					+ "\"cautionStatut\":\"NON_BLOQUEE\",\"reference\":null,\"statut\":\"" + PAIEMENTS.get(id) + "\"}";
		}
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	/** Vehicule d'une nouvelle agence, pour que les tests restent independants. */
	private VehiculeLocation vehicule(int prixJour) {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setAgenceId(SEQUENCE.incrementAndGet());
		vehicule.setMarque("Kia");
		vehicule.setModele("Rio");
		vehicule.setAnnee(2024);
		vehicule.setCategorie(CategorieLocation.CITADINE);
		vehicule.setNbPlaces(5);
		vehicule.setVille("Tunis");
		vehicule.setTarif(new Tarif(BigDecimal.valueOf(prixJour), BigDecimal.valueOf(600), BigDecimal.valueOf(500), 250));
		return vehiculeRepository.save(vehicule);
	}
}
