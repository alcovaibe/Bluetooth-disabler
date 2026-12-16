package com.pulse.bluetoothdisable.privacy;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the two fixed language slots are signed. URLs are never supplied by the server. */
final class PolicyManifest {
    static final int LIMIT = 2048;
    private static final Pattern ENVELOPE = Pattern.compile(
        "[{]\\\"payload\\\":\\\"([A-Za-z0-9_-]{1,512})\\\",\\\"signature\\\":\\\"([A-Za-z0-9_-]{1,128})\\\"[}]");
    private static final String DOCUMENTS =
        "([1-9][0-9]{0,6})[|]([a-f0-9]{64})[|]([1-9][0-9]{0,6})[|]([a-f0-9]{64})";
    private static final Pattern V1 = Pattern.compile("bluetoothdisable-policy-v1[|]([1-9][0-9]{0,5})[|]" + DOCUMENTS);
    private static final Pattern V2 = Pattern.compile("bluetoothdisable-policy-v2[|]([1-9][0-9]{0,5})[|]([1-9][0-9]{0,8})[|]" +
        "([1-9][0-9]{0,5}(?:[.][0-9]{1,3}){1,2})[|]([01])[|]([01])[|]" + DOCUMENTS);

    final int edition, revision, ruSize, enSize;
    final String versionName, ruHash, enHash;
    final boolean notificationEnabled, requiresReaccept;

    private PolicyManifest(Matcher fields, boolean v2) {
        edition = Integer.parseInt(fields.group(1));
        revision = v2 ? Integer.parseInt(fields.group(2)) : edition;
        versionName = v2 ? fields.group(3) : edition + ".0";
        notificationEnabled = !v2 || fields.group(4).equals("1");
        requiresReaccept = !v2 || fields.group(5).equals("1");
        int offset = v2 ? 4 : 0;
        ruSize = Integer.parseInt(fields.group(2 + offset));
        ruHash = fields.group(3 + offset);
        enSize = Integer.parseInt(fields.group(4 + offset));
        enHash = fields.group(5 + offset);
        if (revision < edition || ruSize < 5 || enSize < 5 || ruSize > 2097152 || enSize > 2097152)
            throw new IllegalArgumentException("Invalid document size or revision");
    }

    static PolicyManifest verify(String json, String pin) throws GeneralSecurityException {
        Matcher envelope = ENVELOPE.matcher(json);
        if (json.length() > LIMIT || !envelope.matches()) throw new GeneralSecurityException("Envelope");
        byte[] bytes = Base64.getUrlDecoder().decode(envelope.group(1));
        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(KeyFactory.getInstance("EC").generatePublic(
            new X509EncodedKeySpec(Base64.getDecoder().decode(pin))));
        verifier.update(bytes);
        if (!verifier.verify(Base64.getUrlDecoder().decode(envelope.group(2))))
            throw new GeneralSecurityException("Signature");
        String payload = new String(bytes, StandardCharsets.US_ASCII);
        Matcher v2 = V2.matcher(payload);
        if (v2.matches()) return new PolicyManifest(v2, true);
        Matcher v1 = V1.matcher(payload);
        if (v1.matches()) return new PolicyManifest(v1, false);
        throw new GeneralSecurityException("Policy schema");
    }

    boolean canReplace(PolicyManifest current) {
        if (edition < current.edition || revision < current.revision) return false;
        if (edition > current.edition) return revision > current.revision;
        if (ruSize != current.ruSize || enSize != current.enSize ||
            !ruHash.equals(current.ruHash) || !enHash.equals(current.enHash)) return false;
        return revision > current.revision || (versionName.equals(current.versionName) &&
            notificationEnabled == current.notificationEnabled && requiresReaccept == current.requiresReaccept);
    }
}
