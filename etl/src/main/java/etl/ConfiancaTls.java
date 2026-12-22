package etl;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.CertStore;
import java.security.cert.CertificateFactory;
import java.security.cert.CollectionCertStoreParameters;
import java.security.cert.PKIXBuilderParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509CertSelector;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import javax.net.ssl.CertPathTrustManagerParameters;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Confiança TLS das fontes (ADR-0170). Quem valida o certificado é a JDK: raízes do cacerts, nome do host, validade e
 * algoritmos. O projeto só acrescenta intermediários públicos que alguns portais deixam de enviar no handshake.
 * O intermediário não é âncora de confiança: só entra num caminho que termine numa raiz da JDK. Arquivo errado ou
 * trocado em resources/tls não amplia a confiança.
 */
final class ConfiancaTls {

    /** Uma linha de resources/tls/intermediarios.txt: o arquivo PEM e o SHA-256 do certificado em DER. */
    record Intermediario(String arquivo, String sha256, X509Certificate certificado) {
    }

    private static final String PASTA = "/tls/";
    private static final String INDICE = PASTA + "intermediarios.txt";

    /** Montado uma vez por processo, no primeiro uso. */
    private static final class Padrao {
        static final SSLContext CONTEXTO = contexto(raizesDaJdk(), certificados(intermediarios()));
    }

    private ConfiancaTls() {
    }

    /** Contexto do ETL: as raízes da JDK e os intermediários embarcados. */
    static SSLContext contexto() {
        return Padrao.CONTEXTO;
    }

    /** Contexto com as âncoras e os intermediários dados. Os testes usam com uma autoridade criada na hora. */
    static SSLContext contexto(Set<TrustAnchor> ancoras, Collection<X509Certificate> intermediarios) {
        try {
            PKIXBuilderParameters parametros = new PKIXBuilderParameters(ancoras, new X509CertSelector());
            // O padrão da JDK no TLS é não consultar revogação. Ligada, toda fonte dependeria da resposta da autoridade.
            parametros.setRevocationEnabled(false);
            parametros.addCertStore(CertStore.getInstance("Collection", new CollectionCertStoreParameters(List.copyOf(intermediarios))));
            TrustManagerFactory fabrica = TrustManagerFactory.getInstance("PKIX");
            fabrica.init(new CertPathTrustManagerParameters(parametros));
            SSLContext tls = SSLContext.getInstance("TLS");
            tls.init(null, fabrica.getTrustManagers(), null);
            return tls;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("falha ao montar a confiança TLS", e);
        }
    }

    /** As raízes em que a JDK confia: o cacerts, ou o arquivo que javax.net.ssl.trustStore indicar. */
    static Set<TrustAnchor> raizesDaJdk() {
        try {
            TrustManagerFactory fabrica = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            fabrica.init((KeyStore) null);
            Set<TrustAnchor> ancoras = new HashSet<>();
            for (TrustManager gerente : fabrica.getTrustManagers()) {
                if (gerente instanceof X509TrustManager x509) {
                    for (X509Certificate raiz : x509.getAcceptedIssuers()) {
                        ancoras.add(new TrustAnchor(raiz, null));
                    }
                }
            }
            if (ancoras.isEmpty()) {
                throw new IllegalStateException("a JDK não tem nenhuma raiz de confiança");
            }
            return ancoras;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("falha ao ler as raízes de confiança da JDK", e);
        }
    }

    /** Os intermediários embarcados, na ordem do índice. Arquivo que não confere com o hash do índice para o ETL. */
    static List<Intermediario> intermediarios() {
        List<Intermediario> lidos = new ArrayList<>();
        try {
            CertificateFactory fabrica = CertificateFactory.getInstance("X.509");
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            for (String linha : new String(recurso(INDICE), StandardCharsets.UTF_8).split("\n")) {
                if (linha.isBlank() || linha.startsWith("#")) {
                    continue;
                }
                String[] campos = linha.trim().split("\\s+");
                if (campos.length != 2) {
                    throw new IllegalStateException("linha fora do formato em " + INDICE + ": " + linha);
                }
                X509Certificate certificado;
                try (InputStream pem = new ByteArrayInputStream(recurso(PASTA + campos[0]))) {
                    certificado = (X509Certificate) fabrica.generateCertificate(pem);
                }
                String sha256 = HexFormat.of().formatHex(sha.digest(certificado.getEncoded()));
                if (!sha256.equals(campos[1])) {
                    throw new IllegalStateException(PASTA + campos[0] + " não confere com o hash do índice");
                }
                lidos.add(new Intermediario(campos[0], sha256, certificado));
            }
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("falha ao ler os intermediários de " + PASTA, e);
        }
        return lidos;
    }

    private static List<X509Certificate> certificados(List<Intermediario> intermediarios) {
        List<X509Certificate> certificados = new ArrayList<>();
        for (Intermediario intermediario : intermediarios) {
            certificados.add(intermediario.certificado());
        }
        return certificados;
    }

    private static byte[] recurso(String caminho) throws IOException {
        try (InputStream entrada = ConfiancaTls.class.getResourceAsStream(caminho)) {
            if (entrada == null) {
                throw new IOException("recurso ausente: " + caminho);
            }
            return entrada.readAllBytes();
        }
    }
}
