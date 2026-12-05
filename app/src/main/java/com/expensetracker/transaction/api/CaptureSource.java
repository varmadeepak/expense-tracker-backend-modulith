package com.expensetracker.transaction.api;

/** How the transaction entered the system. Only MANUAL is used until Phase 2. */
public enum CaptureSource {
	MANUAL, ANDROID_NOTIFICATION, SHARED_TEXT, SHARED_IMAGE, CSV
}
