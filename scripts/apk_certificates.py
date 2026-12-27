"""Verify APK certificates through Android's binary ApkVerifier API."""
import base64
from pathlib import Path
import subprocess
import tempfile

# Use the verifier bundled with the installed SDK; no extra network dependency.
VERIFIER_SOURCE = """
import com.android.apksig.ApkVerifier;
import java.io.File;
import java.security.cert.X509Certificate;
import java.util.Base64;
public class ApkCertificates {
    public static void main(String[] args) throws Exception {
        ApkVerifier.Result result = new ApkVerifier.Builder(new File(args[0])).build().verify();
        if (!result.isVerified()) throw new IllegalStateException("APK signature verification failed");
        for (X509Certificate certificate : result.getSignerCertificates()) {
            System.out.println(Base64.getEncoder().encodeToString(certificate.getEncoded()));
        }
    }
}
"""


def apk_certificates(verifier_jar: Path, apk: Path) -> list[bytes]:
    with tempfile.TemporaryDirectory(prefix="apk-verifier-") as directory:
        source = Path(directory) / "ApkCertificates.java"
        source.write_text(VERIFIER_SOURCE)
        # Source-file mode uses JDK 17 and the SDK's own verification library.
        output = subprocess.check_output([
            "java", "-cp", str(verifier_jar), str(source), str(apk),
        ], text=True)
    return [base64.b64decode(line, validate=True) for line in output.splitlines() if line]
