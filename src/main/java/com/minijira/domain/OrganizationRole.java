package com.minijira.domain;

public enum OrganizationRole {
    VIEWER(1),
    MEMBER(2),
    ADMIN(3),
    OWNER(4);

    private final int rank;

    OrganizationRole(int rank) {
        this.rank = rank;
    }

    public boolean hasAtLeast(OrganizationRole required) {
        return this.rank >= required.rank;
    }
}
