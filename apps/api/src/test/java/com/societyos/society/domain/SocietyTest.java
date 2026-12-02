package com.societyos.society.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SocietyTest {

    private static final String CITY_PUNE = "Pune";
    private static final String STATE_MH = "MH";

    @Test
    void createSociety_validInputs_createsInstance() {
        var society = new Society(
            UUID.randomUUID(),
            "test-society",
            "Test Society",
            "Test Society RWA",
            "Residential",
            "123 Main St",
            null,
            CITY_PUNE,
            "Maharashtra",
            "411001",
            "India",
            100,
            null,
            true,
            true,
            SocietyStatus.ACTIVE,
            "ENTERPRISE",
            Instant.now(),
            Instant.now()
        );

        assertEquals("Test Society", society.getName());
        assertEquals(CITY_PUNE, society.getCity());
        assertEquals("Maharashtra", society.getState());
        assertEquals(100, society.getTotalUnits());
        assertTrue(society.isDiscoverableForOnboarding());
    }

    @Test
    void isDiscoverableForOnboarding_onlyWhenPublicAndActive() {
        var activeSociety = new Society(
            null, null, "Active", null, null, null, null, CITY_PUNE, STATE_MH, null, null, 10, null, true, true, SocietyStatus.ACTIVE, null, null, null
        );
        assertTrue(activeSociety.isDiscoverableForOnboarding());

        var suspendedSociety = new Society(
            null, null, "Suspended", null, null, null, null, CITY_PUNE, STATE_MH, null, null, 10, null, true, true, SocietyStatus.SUSPENDED, null, null, null
        );
        assertFalse(suspendedSociety.isDiscoverableForOnboarding());

        var privateSociety = new Society(
            null, null, "Private", null, null, null, null, CITY_PUNE, STATE_MH, null, null, 10, null, false, true, SocietyStatus.ACTIVE, null, null, null
        );
        assertFalse(privateSociety.isDiscoverableForOnboarding());
    }

    @Test
    void blankName_throwsException() {
        assertThrows(IllegalArgumentException.class, () -> new Society(
            null, null, "   ", null, null, null, null, CITY_PUNE, STATE_MH, null, null, 10, null, true, true, SocietyStatus.ACTIVE, null, null, null
        ));
    }

    @Test
    void negativeUnits_throwsException() {
        assertThrows(IllegalArgumentException.class, () -> new Society(
            null, null, "Valid Name", null, null, null, null, CITY_PUNE, STATE_MH, null, null, -1, null, true, true, SocietyStatus.ACTIVE, null, null, null
        ));
    }
}
