package com.spmf.observability;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class AlertInboxServiceTest {

    @Test
    void fingerprintsDeterministically() {
        String first =
                AlertInboxService.fingerprint("alert");

        assertEquals(
                first,
                AlertInboxService.fingerprint("alert")
        );
        assertNotEquals(
                first,
                AlertInboxService.fingerprint("other")
        );
        assertEquals(64, first.length());
    }
}
