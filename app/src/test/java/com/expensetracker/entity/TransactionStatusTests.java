package com.expensetracker.entity;

import static com.expensetracker.entity.TransactionStatus.CONFIRMED;
import static com.expensetracker.entity.TransactionStatus.IGNORED;
import static com.expensetracker.entity.TransactionStatus.PENDING;
import static com.expensetracker.entity.TransactionStatus.REVERSED;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Plain unit test (no Spring, no database) for the status state machine.
 * <p>
 * The rule table below is written by hand, independently of the enum, so the test checks the enum
 * against the plan instead of against itself.
 */
class TransactionStatusTests {

	/** From each status: the statuses it may move to. Anything not listed is illegal. */
	private static final Map<TransactionStatus, Set<TransactionStatus>> ALLOWED = Map.of(
			PENDING,   Set.of(CONFIRMED, IGNORED, REVERSED),
			CONFIRMED, Set.of(REVERSED, IGNORED),
			REVERSED,  Set.of(),
			IGNORED,   Set.of(CONFIRMED));

	/** All 16 (from, to) pairs, including staying in the same status (which is never allowed). */
	@Test
	void everyPairMatchesTheRuleTable() {
		for (TransactionStatus from : TransactionStatus.values()) {
			for (TransactionStatus to : TransactionStatus.values()) {
				boolean expected = ALLOWED.get(from).contains(to);

				assertThat(from.canMoveTo(to))
						.as("%s -> %s", from, to)
						.isEqualTo(expected);
			}
		}
	}

	@Test
	void ruleTableCoversEveryStatus() {
		// Fails loudly if a new status is added without deciding its rules.
		assertThat(ALLOWED.keySet()).containsExactlyInAnyOrder(TransactionStatus.values());
	}

	@Test
	void reversedIsFinal() {
		for (TransactionStatus to : TransactionStatus.values()) {
			assertThat(REVERSED.canMoveTo(to)).as("REVERSED -> %s", to).isFalse();
		}
	}

	@Test
	void stayingInTheSameStatusIsNeverAllowed() {
		for (TransactionStatus status : TransactionStatus.values()) {
			assertThat(status.canMoveTo(status)).as("%s -> %s", status, status).isFalse();
		}
	}

}
