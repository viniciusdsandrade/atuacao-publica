package etl;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.net.spi.InetAddressResolver;
import java.net.spi.InetAddressResolverProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Para os hosts registrados, põe na frente o endereço que aceita conexão (ADR-0092).
 * O cliente HTTP da JDK só tenta o primeiro endereço do nome. Com um nome que resolve para dois servidores e um deles
 * fora do ar, cada requisição que cai no servidor parado espera o limite de conexão inteiro.
 * Os demais hosts seguem com a resolução padrão, sem sonda.
 */
public final class EnderecoQueResponde extends InetAddressResolverProvider {

    private static final Set<String> HOSTS = ConcurrentHashMap.newKeySet();
    private static final int PORTA = 443;
    private static final int LIMITE_DA_SONDA_MS = 3000;

    /** Registra o host cujos endereços passam pela sonda antes de cada resolução. */
    public static void preferir(String host) {
        HOSTS.add(host);
    }

    @Override
    public InetAddressResolver get(Configuration configuracao) {
        InetAddressResolver padrao = configuracao.builtinResolver();
        return new InetAddressResolver() {
            @Override
            public Stream<InetAddress> lookupByName(String host, LookupPolicy politica) throws UnknownHostException {
                Stream<InetAddress> enderecos = padrao.lookupByName(host, politica);
                return HOSTS.contains(host) ? ordenar(enderecos.toList()).stream() : enderecos;
            }

            @Override
            public String lookupByAddress(byte[] endereco) throws UnknownHostException {
                return padrao.lookupByAddress(endereco);
            }
        };
    }

    @Override
    public String name() {
        return "endereco-que-responde";
    }

    /** O primeiro endereço que aceita conexão vai para a frente. Sem nenhum, a ordem não muda. */
    static List<InetAddress> ordenar(List<InetAddress> enderecos) {
        if (enderecos.size() < 2) {
            return enderecos;
        }
        for (InetAddress endereco : enderecos) {
            if (aceitaConexao(endereco)) {
                List<InetAddress> ordenados = new ArrayList<>(enderecos);
                ordenados.remove(endereco);
                ordenados.addFirst(endereco);
                return ordenados;
            }
        }
        return enderecos;
    }

    private static boolean aceitaConexao(InetAddress endereco) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(endereco, PORTA), LIMITE_DA_SONDA_MS);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
