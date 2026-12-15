package com.barnakdimon.ticketbooking.locking;

import com.barnakdimon.ticketbooking.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** A separate table for the experiment, so the real schema needs no version column. */
@IntegrationTest
abstract class LockingLab {

	static final Runnable NO_PAUSE = () -> {
	};

	@Autowired
	JdbcClient jdbc;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@BeforeEach
	void createTable() {
		jdbc.sql("CREATE SCHEMA lab").update();
		jdbc.sql("CREATE TABLE lab.tickets (id BIGINT PRIMARY KEY, status VARCHAR(20) NOT NULL, version INT NOT NULL)")
			.update();
	}

	@AfterEach
	void dropTable() {
		jdbc.sql("DROP SCHEMA lab CASCADE").update();
	}

	void resetTickets(int count) {
		jdbc.sql("TRUNCATE lab.tickets").update();
		jdbc.sql("INSERT INTO lab.tickets SELECT n, 'AVAILABLE', 0 FROM generate_series(1, ?) AS n").param(count).update();
	}

	boolean hold(HoldStrategy strategy, long ticketId, Runnable afterRead) {
		return new TransactionTemplate(transactionManager)
			.execute(status -> strategy.hold(jdbc, ticketId, afterRead));
	}

}
