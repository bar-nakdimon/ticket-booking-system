package com.barnakdimon.ticketbooking.payments;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

/** The mocked provider, with hooks so that a test can cause trouble at an exact moment. */
@Primary
@TestComponent
public class FakePaymentProvider implements PaymentProvider {

	interface Step {

		void run() throws PaymentDeclinedException;

	}

	private volatile MockPaymentProvider provider = newProvider();

	volatile Step beforeCharge;

	volatile Step afterCharge;

	volatile boolean refundsUnavailable;

	final List<String> attempts = new CopyOnWriteArrayList<>();

	/** Keys for which the customer has really paid, and was not refunded. */
	final Set<String> charged = ConcurrentHashMap.newKeySet();

	void reset() {
		provider = newProvider(); // forgets the keys of earlier tests
		beforeCharge = () -> {
		};
		afterCharge = beforeCharge;
		refundsUnavailable = false;
		attempts.clear();
		charged.clear();
	}

	private static MockPaymentProvider newProvider() {
		return new MockPaymentProvider(MockPaymentProvider.Result.SUCCEED);
	}

	@Override
	public void charge(String key, BigDecimal amount) throws PaymentDeclinedException {
		attempts.add(key);
		if (beforeCharge != null) {
			beforeCharge.run();
		}
		provider.charge(key, amount);
		charged.add(key);
		if (afterCharge != null) {
			afterCharge.run();
		}
	}

	@Override
	public boolean refundIfCharged(String key) {
		if (refundsUnavailable) {
			throw new IllegalStateException("The payment provider is unavailable");
		}
		charged.remove(key);
		return provider.refundIfCharged(key);
	}

}
