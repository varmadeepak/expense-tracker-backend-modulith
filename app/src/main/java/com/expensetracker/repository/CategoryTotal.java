package com.expensetracker.repository;

import java.math.BigDecimal;
import java.util.UUID;

/** One row of the by-category query. {@code getCategoryId()} is null for transactions with no category. */
public interface CategoryTotal {

	UUID getCategoryId();

	String getCurrency();

	BigDecimal getTotal();

	long getCount();

}
