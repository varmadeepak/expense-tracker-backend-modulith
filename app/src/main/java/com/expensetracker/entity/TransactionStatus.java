package com.expensetracker.entity;

/** Allowed transitions are enforced by the state machine (M3). */
public enum TransactionStatus {
	PENDING, CONFIRMED, REVERSED, IGNORED;

	 public boolean canMoveTo(TransactionStatus next) {
                return switch (this) {
                        case IGNORED  -> next == CONFIRMED;            // IGNORED -> CONFIRMED only
                        case REVERSED -> false;                          // final: nothing allowed
                        case PENDING  -> (next ==  CONFIRMED || next ==  IGNORED || next ==  REVERSED);
                        case CONFIRMED -> (next == REVERSED || next == IGNORED);
                };
        }
}
