package com.barnakdimon.ticketbooking.locking;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Four ways to change a ticket from AVAILABLE to HELD. Each call runs in its own transaction. */
enum HoldStrategy {

	/** Reads, decides in Java, then writes. Unsafe: the status can change after it was read. */
	NAIVE {
		@Override
		boolean hold(JdbcClient jdbc, long id, Runnable afterRead) {
			String status = jdbc.sql("SELECT status FROM lab.tickets WHERE id = ?").param(id).query(String.class).single();
			afterRead.run();
			if (!status.equals("AVAILABLE")) {
				return false;
			}
			jdbc.sql("UPDATE lab.tickets SET status = 'HELD' WHERE id = ?").param(id).update();
			return true;
		}
	},

	/** Locks the row while reading it, so others wait before they can even check the status. */
	PESSIMISTIC {
		@Override
		boolean hold(JdbcClient jdbc, long id, Runnable afterRead) {
			String status = jdbc.sql("SELECT status FROM lab.tickets WHERE id = ? FOR UPDATE")
				.param(id)
				.query(String.class)
				.single();
			afterRead.run();
			if (!status.equals("AVAILABLE")) {
				return false;
			}
			jdbc.sql("UPDATE lab.tickets SET status = 'HELD' WHERE id = ?").param(id).update();
			return true;
		}
	},

	/** Reads without a lock, and writes only if the version is still the one that was read. */
	OPTIMISTIC {
		@Override
		boolean hold(JdbcClient jdbc, long id, Runnable afterRead) {
			var ticket = jdbc.sql("SELECT status, version FROM lab.tickets WHERE id = ?")
				.param(id)
				.query(VersionedTicket.class)
				.single();
			afterRead.run();
			if (!ticket.status().equals("AVAILABLE")) {
				return false;
			}
			return jdbc.sql("UPDATE lab.tickets SET status = 'HELD', version = version + 1 WHERE id = ? AND version = ?")
				.params(id, ticket.version())
				.update() == 1;
		}
	},

	/** Checks and writes in one statement. This is what the application uses. */
	CONDITIONAL_UPDATE {
		@Override
		boolean hold(JdbcClient jdbc, long id, Runnable afterRead) {
			return jdbc.sql("UPDATE lab.tickets SET status = 'HELD' WHERE id = ? AND status = 'AVAILABLE'")
				.param(id)
				.update() == 1;
		}
	};

	/**
	 * @param afterRead runs between reading and writing, so a test can pause exactly there
	 * @return whether this caller believes that it got the ticket
	 */
	abstract boolean hold(JdbcClient jdbc, long id, Runnable afterRead);

	record VersionedTicket(String status, int version) {
	}

}
