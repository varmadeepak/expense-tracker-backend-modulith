package com.expensetracker.service;

import com.expensetracker.dto.CreateTransactionRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Fingerprint of a create request, used to tell a retry (same key, same request) from a conflict
 * (same key, different request).
 * <p>
 * Only client-supplied fields go in, in a fixed order with field names, so two different requests
 * can't produce the same text. Values are normalized first: 0.1 and 0.10 are the same amount, and
 * 10:00+05:30 and 04:30Z are the same instant.
 */
final class CreateRequestHasher {

	private CreateRequestHasher() {
	}

	/** @return 64-character lowercase hex SHA-256 */
	static String hash(CreateTransactionRequest request) {
		String canonical = "amount=" + request.amount().stripTrailingZeros().toPlainString()
				+ "|currency=" + request.currency()
				+ "|occurredAt=" + request.occurredAt().toInstant()
				+ "|merchant=" + (request.merchant() == null ? "" : request.merchant())
				+ "|paymentMethod=" + request.paymentMethod()
				+ "|categoryId=" + (request.categoryId() == null ? "" : request.categoryId());
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is not available", e);
		}
	}

}
