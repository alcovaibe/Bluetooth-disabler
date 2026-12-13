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
        "[{]\"payload\":\"([A-Za-z0-9_-]{1,512})\",\"signature\":\"([A-Za-z0-9_-]{1,128})\"[}]");
    private static final Pattern DATA = Pattern.compile(
        "bluetoothdisable-policy-v1[|]([1-9][0-9]{0,5})[|]([1-9][0-9]{0,6})[|]([a-f0-9]{64})" +
        "[|]([1-9][0-9]{0,6})[|]([a-f0-9]{64})");

    final int edition, ruSize, enSize;
    final String ruHash, enHash;

    private PolicyManifest(Matcher fields) {
        edition = Integer.parseInt(fields.group(1));
        ruSize = Integer.parseInt(fields.group(2));
        ruHash = fields.group(3);
        enSize = Integer.parseInt(fields.group(4));
        enHash = fields.group(5);
        if (ruSize < 5 || enSize < 5 || ruSize > 2097152 || enSize > 2097152)
            throw new IllegalArgumentException("Invalid document size");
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
        Matcher fields = DATA.matcher(new String(bytes, StandardCharsets.US_ASCII));
        if (!fields.matches()) throw new GeneralSecurityException("Policy schema");
        return new PolicyManifest(fields);
    }

    boolean canReplace(PolicyManifest current) {
        return edition > current.edition || (edition == current.edition &&
            ruSize == current.ruSize && enSize == current.enSize &&
            ruHash.equals(current.ruHash) && enHash.equals(current.enHash));
    }
}
