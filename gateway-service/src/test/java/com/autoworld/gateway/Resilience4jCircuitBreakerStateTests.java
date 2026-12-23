package com.autoworld.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;

class Resilience4jCircuitBreakerStateTests {

	@Test
	void circuitBreakerOpensAfterFailuresAndClosesAfterSuccessfulHalfOpenProbes() throws InterruptedException {
		CircuitBreakerConfig config = CircuitBreakerConfig.custom()
				.slidingWindowSize(4)
				.slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
				.minimumNumberOfCalls(2)
				.failureRateThreshold(50)
				.waitDurationInOpenState(Duration.ofMillis(1))
				.permittedNumberOfCallsInHalfOpenState(2)
				.build();
		CircuitBreaker circuitBreaker = CircuitBreaker.of("state-transition-test", config);

		circuitBreaker.onError(0, TimeUnit.MILLISECONDS, new IllegalStateException("failure"));
		circuitBreaker.onError(0, TimeUnit.MILLISECONDS, new IllegalStateException("failure"));
		assertEquals(CircuitBreaker.State.OPEN, circuitBreaker.getState());

		Thread.sleep(10);
		assertTrue(circuitBreaker.tryAcquirePermission());
		assertEquals(CircuitBreaker.State.HALF_OPEN, circuitBreaker.getState());
		circuitBreaker.onSuccess(0, TimeUnit.MILLISECONDS);
		assertEquals(CircuitBreaker.State.HALF_OPEN, circuitBreaker.getState());
		assertTrue(circuitBreaker.tryAcquirePermission());
		circuitBreaker.onSuccess(0, TimeUnit.MILLISECONDS);
		assertEquals(CircuitBreaker.State.CLOSED, circuitBreaker.getState());
	}
}
