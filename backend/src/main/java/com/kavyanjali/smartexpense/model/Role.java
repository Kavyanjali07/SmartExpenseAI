package com.kavyanjali.smartexpense.model;

/**
 * Application authorization roles.
 *
 * Defaults to USER for new registrations and existing records with a null role.
 * ADMIN must be granted explicitly.
 */
public enum Role {
    USER,
    ADMIN
}

