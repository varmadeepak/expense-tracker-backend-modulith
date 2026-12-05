package com.expensetracker;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Boundary test: fails if any module imports another module's internals
 * or depends on a module not listed in its allowedDependencies.
 */
class ModularityTests {

	static final ApplicationModules modules = ApplicationModules.of(ExpenseTrackerApplication.class);

	@Test
	void verifiesModuleBoundaries() {
		modules.verify();
	}

}
