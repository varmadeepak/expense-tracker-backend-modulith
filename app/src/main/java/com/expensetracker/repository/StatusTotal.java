package com.expensetracker.repository;

import com.expensetracker.entity.TransactionStatus;
import java.math.BigDecimal;

/** One row of the totals query: the sum and the number of transactions for a (currency, status) pair. */
public interface StatusTotal {

	String getCurrency();

	TransactionStatus getStatus();

	BigDecimal getTotal();

	long getCount();

}
