package com.expensetracker.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.expensetracker.dto.CreateTransactionRequest;
import com.expensetracker.entity.PaymentMethod;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Plain unit tests (no Spring, no database) for the request fingerprint. */
class CreateRequestHasherTests {

	private static CreateTransactionRequest request(String amount, String occurredAt, String merchant) {
		return CreateTransactionRequest.builder()
				.amount(new BigDecimal(amount))
				.currency("INR")
				.occurredAt(OffsetDateTime.parse(occurredAt))
				.merchant(merchant)
				.paymentMethod(PaymentMethod.UPI)
				.categoryId(null)
				.build();
	}

	@Test
	void sameRequestGivesSameHash() {
		String a = CreateRequestHasher.hash(request("1", "2026-12-20T10:00:00Z", "Cafe"));
		String b = CreateRequestHasher.hash(request("1", "2026-12-20T10:00:00Z", "Cafe"));

		assertThat(a).isEqualTo(b).hasSize(64);
	}

	@Test
	void equivalentAmountsAndInstantsGiveSameHash() {
		String a = CreateRequestHasher.hash(request("0.1", "2026-12-20T10:00:00+05:30", "Cafe"));
		String b = CreateRequestHasher.hash(request("0.10", "2026-12-20T04:30:00Z", "Cafe"));
		String c = CreateRequestHasher.hash(request("100", "2026-12-20T10:00:00Z", "Cafe"));
		String d = CreateRequestHasher.hash(request("100.0000", "2026-12-20T10:00:00Z", "Cafe"));

		assertThat(a).isEqualTo(b);
		assertThat(c).isEqualTo(d);
	}

	@Test
	void anyDifferentFieldGivesADifferentHash() {
		String base = CreateRequestHasher.hash(request("1", "2026-12-20T10:00:00Z", "Cafe"));

		assertThat(CreateRequestHasher.hash(request("2", "2026-12-20T10:00:00Z", "Cafe"))).isNotEqualTo(base);
		assertThat(CreateRequestHasher.hash(request("1", "2026-12-20T10:00:01Z", "Cafe"))).isNotEqualTo(base);
		assertThat(CreateRequestHasher.hash(request("1", "2026-12-20T10:00:00Z", "Cafe2"))).isNotEqualTo(base);
		assertThat(CreateRequestHasher.hash(request("1", "2026-12-20T10:00:00Z", null))).isNotEqualTo(base);
	}

	@Test
	void categoryIsPartOfTheHash() {
		CreateTransactionRequest withCategory = CreateTransactionRequest.builder()
				.amount(new BigDecimal("1")).currency("INR")
				.occurredAt(OffsetDateTime.parse("2026-12-20T10:00:00Z"))
				.paymentMethod(PaymentMethod.UPI).categoryId(UUID.randomUUID()).build();

		assertThat(CreateRequestHasher.hash(withCategory))
				.isNotEqualTo(CreateRequestHasher.hash(request("1", "2026-12-20T10:00:00Z", null)));
	}

}
