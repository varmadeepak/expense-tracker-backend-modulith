/**
 * Shared kernel: small primitives every module may use (money, ids, current user, error format).
 * <p>
 * Rule: no business logic here. If a class makes a business decision, it belongs in a module.
 */
@ApplicationModule(displayName = "Common", type = ApplicationModule.Type.OPEN)
package com.expensetracker.common;

import org.springframework.modulith.ApplicationModule;
