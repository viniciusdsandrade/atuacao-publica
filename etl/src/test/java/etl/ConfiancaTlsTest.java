package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A regra de confiança do ETL (ADR-0170): a JDK valida o certificado da fonte, e o intermediário embarcado só completa
 * a cadeia. O teste cria uma autoridade na hora com o keytool da JDK e sobe um servidor HTTPS local para cada caso.
 */
class ConfiancaTlsTest {

    private static final char[] SENHA = "so-para-o-teste".toCharArray();

    @TempDir
    static Path pasta;

    private static X509Certificate raiz;
    private static X509Certificate intermediaria;

    @BeforeAll
    static void criarAutoridade() throws Exception {
        // Chaves primeiro, em paralelo: cada chamada do keytool é um processo.
        emParalelo(
                () -> chave("raiz", "CN=Raiz de teste", "-ext", "bc:c=ca:true"),
                () -> chave("intermediaria", "CN=Intermediaria de teste"),
                () -> chave("folha", "CN=Folha de teste"),
                () -> chave("vencida", "CN=Folha vencida"),
                () -> chave("outro-nome", "CN=Folha de outro nome"),
                () -> chave("autoassinado", "CN=Autoassinado de teste", "-ext", "san=ip:127.0.0.1"));
        emParalelo(() -> pedido("intermediaria"), () -> pedido("folha"), () -> pedido("vencida"), () -> pedido("outro-nome"));
        emParalelo(
                () -> assinar("raiz", "intermediaria", "-ext", "bc:c=ca:true,pathlen:0", "-ext", "ku:c=keyCertSign,cRLSign"),
                () -> assinar("intermediaria", "folha", "-ext", "san=ip:127.0.0.1"),
                () -> assinar("intermediaria", "vencida", "-ext", "san=ip:127.0.0.1", "-startdate", "-3d", "-validity", "1"),
                () -> assinar("intermediaria", "outro-nome", "-ext", "san=dns:outro.invalid"));
        raiz = (X509Certificate) cofre("raiz").getCertificate("raiz");
        intermediaria = assinado("intermediaria");
    }

    @Test
    void cadeiaIncompletaPassaQuandoOIntermediarioEstaEmbarcado() throws Exception {
        try (Servidor servidor = new Servidor("folha", assinado("folha"))) {
            Http http = new Http("teste/0", 1, ConfiancaTls.contexto(ancora(raiz), List.of(intermediaria)));
            assertEquals(200, http.get(servidor.url(), "*/*").status());
            assertEquals("nenhuma", http.tentativasFalhas());
        }
    }

    @Test
    void cadeiaIncompletaERecusadaSemOIntermediario() throws Exception {
        try (Servidor servidor = new Servidor("folha", assinado("folha"))) {
            Http http = new Http("teste/0", 1, ConfiancaTls.contexto(ancora(raiz), List.of()));
            assertThrows(Http.CertificadoRecusado.class, () -> http.get(servidor.url(), "*/*"));
            // Uma tentativa só: certificado inválido não melhora com a repetição.
            assertEquals("certificado recusado ×1", http.tentativasFalhas());
        }
    }

    @Test
    void certificadoAutoassinadoERecusadoMesmoEmbarcado() throws Exception {
        X509Certificate autoassinado = (X509Certificate) cofre("autoassinado").getCertificate("autoassinado");
        try (Servidor servidor = new Servidor("autoassinado", autoassinado)) {
            // O arquivo embarcado não é âncora: pôr o próprio certificado do servidor na lista não o torna confiável.
            Http http = new Http("teste/0", 1, ConfiancaTls.contexto(ancora(raiz), List.of(intermediaria, autoassinado)));
            assertThrows(Http.CertificadoRecusado.class, () -> http.get(servidor.url(), "*/*"));
        }
    }

    @Test
    void cadeiaQueNaoChegaAUmaRaizConhecidaERecusada() throws Exception {
        X509Certificate outraRaiz = (X509Certificate) cofre("autoassinado").getCertificate("autoassinado");
        try (Servidor servidor = new Servidor("folha", assinado("folha"))) {
            Http http = new Http("teste/0", 1, ConfiancaTls.contexto(ancora(outraRaiz), List.of(intermediaria, raiz)));
            assertThrows(Http.CertificadoRecusado.class, () -> http.get(servidor.url(), "*/*"));
        }
    }

    @Test
    void certificadoVencidoERecusado() throws Exception {
        try (Servidor servidor = new Servidor("vencida", assinado("vencida"))) {
            Http http = new Http("teste/0", 1, ConfiancaTls.contexto(ancora(raiz), List.of(intermediaria)));
            assertThrows(Http.CertificadoRecusado.class, () -> http.get(servidor.url(), "*/*"));
        }
    }

    @Test
    void certificadoDeOutroNomeERecusado() throws Exception {
        try (Servidor servidor = new Servidor("outro-nome", assinado("outro-nome"))) {
            Http http = new Http("teste/0", 1, ConfiancaTls.contexto(ancora(raiz), List.of(intermediaria)));
            assertThrows(Http.CertificadoRecusado.class, () -> http.get(servidor.url(), "*/*"));
        }
    }

    @Test
    void recusasSeguidasTiramOHostDoProcesso() throws Exception {
        try (Servidor servidor = new Servidor("folha", assinado("folha"))) {
            Http http = new Http("teste/0", 1, ConfiancaTls.contexto(ancora(raiz), List.of()));
            for (int i = 0; i < Http.LIMITE_SEM_CONEXAO; i++) {
                assertThrows(Http.CertificadoRecusado.class, () -> http.get(servidor.url(), "*/*"));
            }
            Http.SemConexao fora = assertThrows(Http.SemConexao.class, () -> http.get(servidor.url(), "*/*"));
            assertTrue(fora.getMessage().contains("certificado recusado"), fora.getMessage());
            // Sem resposta, o status é 0, como nas outras falhas de rede.
            assertEquals(0, http.status(servidor.url()));
        }
    }

    @Test
    void falhaQueNaoEDeCertificadoNaoContaComoRecusa() {
        assertNull(Http.certificadoRecusado(new IOException("conexão caiu")));
        assertNull(Http.certificadoRecusado(new javax.net.ssl.SSLHandshakeException("Received fatal alert: handshake_failure")));
    }

    @Test
    void intermediariosEmbarcadosSaoAutoridadesAssinadasPorRaizDaJdk() throws Exception {
        Set<TrustAnchor> raizes = ConfiancaTls.raizesDaJdk();
        List<ConfiancaTls.Intermediario> embarcados = ConfiancaTls.intermediarios();
        assertFalse(embarcados.isEmpty());
        for (ConfiancaTls.Intermediario embarcado : embarcados) {
            X509Certificate certificado = embarcado.certificado();
            assertTrue(certificado.getBasicConstraints() >= 0, embarcado.arquivo() + " não é certificado de autoridade");
            // Sem conferir o prazo: intermediário vencido deixa de completar a cadeia, e o teste não vira bomba-relógio.
            assertTrue(assinadoPorAlguma(certificado, raizes), embarcado.arquivo() + " não foi assinado por uma raiz da JDK");
        }
    }

    private static boolean assinadoPorAlguma(X509Certificate certificado, Set<TrustAnchor> raizes) {
        for (TrustAnchor ancora : raizes) {
            X509Certificate candidata = ancora.getTrustedCert();
            if (candidata.getSubjectX500Principal().equals(certificado.getIssuerX500Principal())) {
                try {
                    certificado.verify(candidata.getPublicKey());
                    return true;
                } catch (GeneralSecurityException assinaturaDeOutraChave) {
                    // raiz de mesmo nome e outra chave: segue para a próxima
                }
            }
        }
        return false;
    }

    private static Set<TrustAnchor> ancora(X509Certificate certificado) {
        return Set.of(new TrustAnchor(certificado, null));
    }

    /** Servidor HTTPS local que envia só o certificado dado, sem o intermediário: a cadeia incompleta dos portais. */
    private static final class Servidor implements AutoCloseable {
        private final HttpsServer servidor;

        Servidor(String nome, X509Certificate certificado) throws Exception {
            KeyStore cofre = KeyStore.getInstance("PKCS12");
            cofre.load(null, null);
            cofre.setKeyEntry("servidor", (PrivateKey) cofre(nome).getKey(nome, SENHA), SENHA, new Certificate[] { certificado });
            KeyManagerFactory chaves = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            chaves.init(cofre, SENHA);
            SSLContext tls = SSLContext.getInstance("TLS");
            tls.init(chaves.getKeyManagers(), null, null);
            servidor = HttpsServer.create(new InetSocketAddress(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), 0), 0);
            servidor.setHttpsConfigurator(new HttpsConfigurator(tls));
            servidor.createContext("/", troca -> {
                byte[] corpo = "ok".getBytes(StandardCharsets.UTF_8);
                troca.sendResponseHeaders(200, corpo.length);
                troca.getResponseBody().write(corpo);
                troca.close();
            });
            servidor.start();
        }

        String url() {
            return "https://127.0.0.1:" + servidor.getAddress().getPort() + "/";
        }

        @Override
        public void close() {
            servidor.stop(0);
        }
    }

    private static void chave(String nome, String dn, String... extras) throws Exception {
        List<String> argumentos = new ArrayList<>(List.of("-genkeypair", "-alias", nome, "-keyalg", "EC", "-groupname", "secp256r1",
                "-dname", dn, "-validity", "2"));
        argumentos.addAll(List.of(extras));
        keytool(nome, argumentos);
    }

    private static void pedido(String nome) throws Exception {
        keytool(nome, List.of("-certreq", "-alias", nome, "-file", pasta.resolve(nome + ".csr").toString()));
    }

    private static void assinar(String autoridade, String nome, String... extras) throws Exception {
        List<String> argumentos = new ArrayList<>(List.of("-gencert", "-alias", autoridade, "-rfc", "-validity", "2",
                "-infile", pasta.resolve(nome + ".csr").toString(), "-outfile", pasta.resolve(nome + ".pem").toString()));
        argumentos.addAll(List.of(extras));
        keytool(autoridade, argumentos);
    }

    /** Cada nome tem o seu cofre PKCS12 na pasta temporária, com a chave privada. */
    private static void keytool(String cofre, List<String> argumentos) throws Exception {
        List<String> comando = new ArrayList<>();
        comando.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
        comando.addAll(argumentos);
        comando.addAll(List.of("-keystore", pasta.resolve(cofre + ".p12").toString(), "-storetype", "PKCS12",
                "-storepass", new String(SENHA)));
        Process processo = new ProcessBuilder(comando).redirectErrorStream(true).start();
        String saida = new String(processo.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (processo.waitFor() != 0) {
            throw new IllegalStateException("keytool " + argumentos.getFirst() + " falhou: " + saida);
        }
    }

    private static KeyStore cofre(String nome) throws Exception {
        KeyStore cofre = KeyStore.getInstance("PKCS12");
        try (InputStream entrada = Files.newInputStream(pasta.resolve(nome + ".p12"))) {
            cofre.load(entrada, SENHA);
        }
        return cofre;
    }

    private static X509Certificate assinado(String nome) throws Exception {
        try (InputStream entrada = Files.newInputStream(pasta.resolve(nome + ".pem"))) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(entrada);
        }
    }

    private interface Passo {
        void rodar() throws Exception;
    }

    private static void emParalelo(Passo... passos) throws Exception {
        List<Thread> linhas = new ArrayList<>();
        List<Exception> falhas = java.util.Collections.synchronizedList(new ArrayList<>());
        for (Passo passo : passos) {
            linhas.add(Thread.ofPlatform().start(() -> {
                try {
                    passo.rodar();
                } catch (Exception e) {
                    falhas.add(e);
                }
            }));
        }
        for (Thread linha : linhas) {
            linha.join();
        }
        if (!falhas.isEmpty()) {
            throw falhas.getFirst();
        }
    }
}
