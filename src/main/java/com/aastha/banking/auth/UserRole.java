package com.aastha.banking.auth;

/**
 * Operator roles.
 *
 * <p>{@code ADMIN} manages users and can do everything, {@code TELLER} handles day-to-day
 * customer and money operations but cannot manage users or read the audit log, and
 * {@code AUDITOR} is read-only (including access to the audit log).
 */
public enum UserRole {

	ADMIN, TELLER, AUDITOR

}
