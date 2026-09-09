package com.water.supply.security;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RequireRolesCheckTest {
    @Test
    void allowsWhenUserHasAnyRequiredRole() {
        assertTrue(RequireRolesCheck.matches(Set.of("operator", "paymanager"),
                new String[]{"admin", "paymanager"}));
    }

    @Test
    void deniesWhenUserHasNoRequiredRole() {
        assertFalse(RequireRolesCheck.matches(Set.of("operator"),
                new String[]{"admin", "paymanager"}));
    }

    @Test
    void emptyRequirementsAllow() {
        assertTrue(RequireRolesCheck.matches(Set.of(), new String[0]));
    }

    @Test
    void nullUserRolesDenyRequiredRole() {
        assertFalse(RequireRolesCheck.matches(null, new String[]{"paymanager"}));
    }
}
