package com.pulse.bluetoothdisable.removal.adb;

import org.junit.Test;
import static org.junit.Assert.*;

public class AdbCompatibilityTest {
    @Test public void apiBoundaries() {
        for (int api = 26; api <= 29; api++)
            assertEquals(AdbCompatibility.Result.LEGACY_NO_PAIRING, AdbCompatibility.assess(api));
        for (int api = 30; api <= 37; api++)
            assertEquals(AdbCompatibility.Result.LOCAL_IDENTITY_UNVERIFIED, AdbCompatibility.assess(api));
        assertEquals(AdbCompatibility.Result.UNQUALIFIED_API, AdbCompatibility.assess(25));
        assertEquals(AdbCompatibility.Result.UNQUALIFIED_API, AdbCompatibility.assess(38));
    }

    @Test public void noOperationOrUnrecognizedVersionIsAuthorized() {
        for (int api = 25; api <= 38; api++) {
            for (int version = 0; version <= 2; version++) {
                for (AdbCompatibility.Operation op : AdbCompatibility.Operation.values())
                    assertFalse(AdbCompatibility.permits(version, api, op));
                assertFalse(AdbCompatibility.permits(version, api, null));
            }
        }
    }
}
