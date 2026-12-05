package org.objectspace.certloader;

import org.junit.jupiter.api.Test;
import org.objectspace.certloader.config.CertManagerConfig;
import org.objectspace.certloader.config.LoaderType;
import org.objectspace.certloader.loader.CertLoader;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class CertManagerTest {

    @Test
    void testLoadConfigFromJson() throws Exception {
        String json = """
                {
                    "type": "MINIVAULT",
                    "initialtimeout": "30s",
                    "tlsminversion": "TLSv1.3",
                    "minivault": {
                        "baseurl": "https://vault.example.com:8200",
                        "parenttoken": "s.parent-secret-123",
                        "tokentype": "client_cert",
                        "tokenpolicies": ["client-policy"],
                        "certtype": "client_cert",
                        "dnss": ["api.internal.local"],
                        "uris": ["spiffe://internal.local/api"],
                        "certttl": "24h",
                        "certinterval": "12h",
                        "usesystempool": true
                    }
                }
                """;

        CertManagerConfig config = CertManager.loadConfigFromJson(json);
        assertThat(config).isNotNull();
        assertThat(config.getType()).isEqualTo(LoaderType.MINIVAULT);
        assertThat(config.getInitialTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(config.getTlsMinVersion()).isEqualTo("TLSv1.3");

        assertThat(config.getVault()).isNotNull();
        assertThat(config.getVault().getBaseUrl()).isEqualTo("https://vault.example.com:8200");
        assertThat(config.getVault().getParentToken()).isEqualTo("s.parent-secret-123");
        assertThat(config.getVault().getDnss()).contains("api.internal.local");
        assertThat(config.getVault().getUris()).contains("spiffe://internal.local/api");
        assertThat(config.getVault().getCertTtl()).isEqualTo(Duration.ofHours(24));
        assertThat(config.getVault().getCertInterval()).isEqualTo(Duration.ofHours(12));
    }

    @Test
    void testLoadConfigFromToml() throws Exception {
        String toml = """
                [clienttls]
                type = "minivault"

                [clienttls.minivault]
                baseurl = "https://minivault.grpc-system.k8s.ub.unibas.ch/api/v1"
                parenttoken = "pa.22f09dfd1cbfbe9f.c17b29cb2b730533"
                tokentype = "client_cert"
                tokenpolicies = ["wsbroker.client"]
                certtype = "client_cert"
                uris = ["wsbroker:client:mediathek:rfidreader:01", "wsbroker:channel:mediathek01"]
                ca = ["certs/minivault.ca.pem"]
                usesystempool = false
                """;

        CertManagerConfig config = CertManager.loadConfigFromToml(toml);
        assertThat(config).isNotNull();
        assertThat(config.getType()).isEqualTo(LoaderType.MINIVAULT);
        assertThat(config.getVault()).isNotNull();
        assertThat(config.getVault().getBaseUrl()).isEqualTo("https://minivault.grpc-system.k8s.ub.unibas.ch/api/v1");
        assertThat(config.getVault().getParentToken()).isEqualTo("pa.22f09dfd1cbfbe9f.c17b29cb2b730533");
        assertThat(config.getVault().getUris()).containsExactly("wsbroker:client:mediathek:rfidreader:01", "wsbroker:channel:mediathek01");
        assertThat(config.getVault().getCa()).containsExactly("certs/minivault.ca.pem");
        assertThat(config.getVault().isUseSystemPool()).isFalse();
    }

    @Test
    void testLoadDirectConfigFromToml() throws Exception {
        String toml = """
                type = "dev"
                [dev]
                commonname = "test-reader"
                uris = ["spiffe://ub.unibas.ch/test"]
                """;

        CertManagerConfig config = CertManager.loadConfigFromToml(toml);
        assertThat(config).isNotNull();
        assertThat(config.getType()).isEqualTo(LoaderType.DEV);
        assertThat(config.getDev()).isNotNull();
        assertThat(config.getDev().getCommonName()).isEqualTo("test-reader");
        assertThat(config.getDev().getUris()).containsExactly("spiffe://ub.unibas.ch/test");
    }

    @Test
    void testCreateDevClientLoaderFromConfig() {
        CertManagerConfig config = CertManagerConfig.builder()
                .type(LoaderType.DEV)
                .build();

        try (CertLoader loader = CertManager.createClientLoader(config)) {
            assertThat(loader).isNotNull();
            assertThat(loader.getCurrentCertificate()).isNotNull();
            assertThat(loader.getSSLContext()).isNotNull();
            assertThat(loader.getHttpClient()).isNotNull();
        }
    }
}