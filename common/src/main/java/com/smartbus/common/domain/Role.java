package com.smartbus.common.domain;

public enum Role {
    PASSENGER,
    DRIVER,
    OPERATOR,
    ADMIN;

    public String authority() {
        return "ROLE_" + name();
    }
}
