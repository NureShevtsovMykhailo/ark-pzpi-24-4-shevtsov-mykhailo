package moodtrace.admin;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Перегляд сертифікатів: строк дії та стан. Приватні ключі не зчитуються й не повертаються. */
public final class CertificateInspector {
    private static final int WARNING_DAYS = 30;

    private CertificateInspector() {}

    public record Info(String alias, String subject, String issuer, Instant notBefore,
                       Instant notAfter, long daysLeft, String status) {}

    public static List<Info> fromKeyStore(Path file, char[] password, Instant now)
            throws IOException, GeneralSecurityException {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(file)) {
            store.load(in, password);
        }
        List<Info> result = new ArrayList<>();
        for (String alias : Collections.list(store.aliases())) {
            if (store.getCertificate(alias) instanceof X509Certificate c) {
                result.add(info(alias, c, now));
            }
        }
        return result;
    }

    public static Info fromPem(String pem, Instant now) throws GeneralSecurityException {
        var cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)));
        return info(null, (X509Certificate) cert, now);
    }

    static Info info(String alias, X509Certificate c, Instant now) {
        Instant from = c.getNotBefore().toInstant();
        Instant to = c.getNotAfter().toInstant();
        long days = Duration.between(now, to).toDays();
        String status = now.isBefore(from) ? "NOT_YET_VALID"
                : now.isAfter(to) ? "EXPIRED"
                : days < WARNING_DAYS ? "EXPIRES_SOON" : "VALID";
        return new Info(alias, c.getSubjectX500Principal().getName(),
                c.getIssuerX500Principal().getName(), from, to, days, status);
    }
}
