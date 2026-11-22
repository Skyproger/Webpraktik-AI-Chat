package ru.webpraktik.assistant;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/** HTTP clients for the model server. */
final class HttpClients {

    private HttpClients() {
    }

    /**
     * A client that trusts the JDK certificate authorities and, when caCert is given, the certificates
     * of that PEM file (for example the Russian Trusted Root CA that GigaChat certificates chain to).
     */
    static HttpClient create(Duration connectTimeout, Path caCert) {
        HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(connectTimeout);
        if (caCert != null) {
            builder.sslContext(sslContext(caCert));
        }
        return builder.build();
    }

    private static SSLContext sslContext(Path caCert) {
        try {
            KeyStore trusted = KeyStore.getInstance(KeyStore.getDefaultType());
            trusted.load(null, null);
            TrustManagerFactory jdk = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            jdk.init((KeyStore) null);
            int index = 0;
            for (var manager : jdk.getTrustManagers()) {
                if (manager instanceof javax.net.ssl.X509TrustManager x509) {
                    for (var issuer : x509.getAcceptedIssuers()) {
                        trusted.setCertificateEntry("jdk-" + index++, issuer);
                    }
                }
            }
            int added = 0;
            try (InputStream in = Files.newInputStream(caCert)) {
                for (Certificate certificate : CertificateFactory.getInstance("X.509").generateCertificates(in)) {
                    trusted.setCertificateEntry("extra-" + added++, certificate);
                }
            }
            if (added == 0) {
                throw new IllegalArgumentException("LLM_CA_CERT has no certificates: " + caCert);
            }
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(trusted);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, factory.getTrustManagers(), null);
            return context;
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalArgumentException("cannot read LLM_CA_CERT " + caCert + ": " + e.getMessage(), e);
        }
    }
}
