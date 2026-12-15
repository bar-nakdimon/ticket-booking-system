package com.barnakdimon.ticketbooking.payments;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Pretends to charge. It remembers charges in memory only, so it forgets them on restart. */
@Component
class MockPaymentProvider implements PaymentProvider {

	enum Result {

		SUCCEED, DECLINE, UNAVAILABLE

	}

	private enum State {

		CHARGED, REFUNDED, BLOCKED

	}

	private final Result result;

	private final Map<String, State> keys = new ConcurrentHashMap<>();

	MockPaymentProvider(@Value("${payments.mock-result}") Result result) {
		this.result = result;
	}

	@Override
	public void charge(String key, BigDecimal amount) throws PaymentDeclinedException {
		switch (result) {
			case SUCCEED -> {
				if (keys.computeIfAbsent(key, unused -> State.CHARGED) != State.CHARGED) {
					throw new PaymentDeclinedException();
				}
			}
			case DECLINE -> throw new PaymentDeclinedException();
			case UNAVAILABLE -> throw new IllegalStateException("The payment provider is unavailable");
		}
	}

	@Override
	public boolean refundIfCharged(String key) {
		return keys.compute(key, (unused,
				state) -> state == null || state == State.BLOCKED ? State.BLOCKED : State.REFUNDED) == State.REFUNDED;
	}

}
