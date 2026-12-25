package com.example.meetingroombooking.platform;

import com.example.meetingroombooking.common.exception.TooManyRequestsException;
import com.example.meetingroombooking.common.exception.UnauthorizedException;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PlatformKeyGuardTest {

    private static final String KEY = "a-long-enough-platform-key-for-the-tests-0123456789";

    @Test
    void acceptsTheConfiguredKey() {
        PlatformKeyGuard guard = new PlatformKeyGuard(KEY, 10);

        assertDoesNotThrow(() -> guard.require("1.1.1.1", KEY));
    }

    @Test
    void refusesMissingOrWrongKeys() {
        PlatformKeyGuard guard = new PlatformKeyGuard(KEY, 1000);

        for (String provided : new String[] {null, "", "wrong", KEY + "x", KEY.substring(1), KEY.toUpperCase(Locale.ROOT)}) {
            UnauthorizedException error =
                    assertThrows(UnauthorizedException.class, () -> guard.require("1.1.1.1", provided));
            assertEquals("Invalid platform key", error.getMessage());
        }
    }

    @Test
    void isSwitchedOffWhenNoKeyIsConfigured() {
        for (String configured : new String[] {null, "", "   "}) {
            PlatformKeyGuard guard = new PlatformKeyGuard(configured, 10);

            UnauthorizedException error =
                    assertThrows(UnauthorizedException.class, () -> guard.require("1.1.1.1", KEY));
            assertEquals("The platform API is not enabled", error.getMessage());
        }
    }

    @Test
    void refusesAKeyThatIsTooShortToBeSafe() {
        assertThrows(IllegalStateException.class, () -> new PlatformKeyGuard("short-key", 10));
    }

    @Test
    void throttlesRepeatedFailuresOfTheSameAddress() {
        PlatformKeyGuard guard = new PlatformKeyGuard(KEY, 3);

        for (int i = 0; i < 3; i++) {
            assertThrows(UnauthorizedException.class, () -> guard.require("1.1.1.1", "wrong"));
        }
        assertThrows(TooManyRequestsException.class, () -> guard.require("1.1.1.1", "wrong"));
        // another address has an allowance of its own
        assertThrows(UnauthorizedException.class, () -> guard.require("2.2.2.2", "wrong"));
    }

    @Test
    void aCorrectKeyIsNeverThrottled() {
        PlatformKeyGuard guard = new PlatformKeyGuard(KEY, 1);

        assertThrows(UnauthorizedException.class, () -> guard.require("1.1.1.1", "wrong"));
        assertThrows(TooManyRequestsException.class, () -> guard.require("1.1.1.1", "wrong"));

        assertDoesNotThrow(() -> guard.require("1.1.1.1", KEY));
    }
}