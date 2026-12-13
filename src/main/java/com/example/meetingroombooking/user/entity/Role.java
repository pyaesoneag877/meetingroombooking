package com.example.meetingroombooking.user.entity;

public enum Role {
    OWNER(3),
    ADMIN(2),
    STAFF(1),
    CUSTOMER(0);

    private final int rank;

    Role(int rank) {
        this.rank = rank;
    }

    public boolean outranks(Role other) {
        return this.rank > other.rank;
    }

    public boolean isAdmin() {
        return this == OWNER || this == ADMIN;
    }
}