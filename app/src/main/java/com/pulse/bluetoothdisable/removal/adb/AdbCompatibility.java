package com.pulse.bluetoothdisable.removal.adb;

/** Offline capability assessment only. No transport, address, command text or pairing secrets. */
public final class AdbCompatibility {
    private AdbCompatibility() {}

    public enum Result { LEGACY_NO_PAIRING, LOCAL_IDENTITY_UNVERIFIED, UNQUALIFIED_API }

    public static Result assess(int api) {
        if (api < 26 || api > 37) return Result.UNQUALIFIED_API;
        if (api < 30) return Result.LEGACY_NO_PAIRING;
        return Result.LOCAL_IDENTITY_UNVERIFIED;
    }

    /** DO-33: no approved wire operations. Unknown protocol versions always fail closed. */
    public static final int POLICY_VERSION = 1;
    public enum Operation { OWNER_STATUS, POLICY_STATUS, RESTORE, REMOVE_OWNER }

    public static boolean permits(int version, int api, Operation operation) {
        if (version != POLICY_VERSION || operation == null) return false;
        switch (assess(api)) {
            case LEGACY_NO_PAIRING:
            case LOCAL_IDENTITY_UNVERIFIED:
            case UNQUALIFIED_API:
            default:
                return false;
        }
    }
}
