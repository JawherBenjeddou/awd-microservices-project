package com.autoworld.vehiclerental.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.autoworld.vehiclerental.entity.VerificationAgence;
import com.autoworld.vehiclerental.exception.ResourceNotFoundException;
import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.repository.VerificationAgenceRepository;

import feign.FeignException;
import feign.Request;
import feign.Response;

class ProfilesClientFallbackFactoryTests {

	private VerificationAgenceRepository verificationRepository;
	private ProfilesClientFallbackFactory factory;

	@BeforeEach
	void setUp() {
		verificationRepository = mock(VerificationAgenceRepository.class);
		factory = new ProfilesClientFallbackFactory(new ProfilesClientFallback(verificationRepository));
	}

	@Test
	void ms5NotFoundStaysNotFound() {
		ProfilesClient client = factory.create(feignError(404));

		assertThrows(ResourceNotFoundException.class, () -> client.profil(9L));
	}

	@Test
	void ms5NotFoundWrappedInAnotherExceptionStaysNotFound() {
		ProfilesClient client = factory.create(new RuntimeException("circuit breaker", feignError(404)));

		assertThrows(ResourceNotFoundException.class, () -> client.profil(9L));
	}

	@Test
	void ms5ServerErrorBecomesServiceUnavailable() {
		ProfilesClient client = factory.create(feignError(500));

		assertThrows(ServiceUnavailableException.class, () -> client.profil(9L));
	}

	@Test
	void timeoutBecomesServiceUnavailable() {
		ProfilesClient client = factory.create(new RuntimeException("timeout", new SocketTimeoutException("Read timed out")));

		assertThrows(ServiceUnavailableException.class, () -> client.profil(9L));
	}

	@Test
	void verificationStillFallsBackToTheLocalDatabase() {
		when(verificationRepository.findByAgenceId(5L)).thenReturn(Optional.of(new VerificationAgence(5L, true)));
		when(verificationRepository.findByAgenceId(6L)).thenReturn(Optional.of(new VerificationAgence(6L, false)));
		ProfilesClient client = factory.create(feignError(404));

		assertTrue(client.estVerifiee(5L));
		assertFalse(client.estVerifiee(6L));
		assertThrows(ServiceUnavailableException.class, () -> client.estVerifiee(7L));
	}

	private FeignException feignError(int status) {
		Request request = Request.create(Request.HttpMethod.GET, "http://professional-service/api/pros/9",
				Map.of(), null, StandardCharsets.UTF_8, null);
		Response response = Response.builder().status(status).reason("test").request(request)
				.headers(Map.of()).body(new byte[0]).build();
		return FeignException.errorStatus("ProfilesClient#profil(Long)", response);
	}
}
