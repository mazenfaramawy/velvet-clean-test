package com.werkhaus.velvet.identity.domain;

public enum OrganizationStatus {
    ACTIVE,
    /** Nobody in the organization can sign in; data is kept. */
    SUSPENDED
}
