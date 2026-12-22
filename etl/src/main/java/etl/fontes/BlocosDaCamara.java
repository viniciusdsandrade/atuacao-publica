package etl.fontes;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import etl.Json;
import etl.Orientacao;
import etl.Texto;

/**
 * Partidos de cada bloco parlamentar da Câmara, com a data de entrada e de saída (ADR-0146). O arquivo de orientações só
 * traz o rótulo do bloco, quase sempre truncado: "Bl UniPpPsd...".
 */
final class BlocosDaCamara {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final String FEDERACAO = "2";
    /** Pedaços do rótulo: "PlFdrPTUniPp" tem Pl, Fdr, PT, Uni e Pp. */
    private static final Pattern PEDACO = Pattern.compile("\\p{Lu}+(?=\\p{Lu}\\p{Ll})|\\p{Lu}\\p{Ll}+|\\p{Lu}+");
    private static final Map<String, String> APELIDOS = Map.of("SD", "SOLIDARIEDADE");

    private record Membro(String partido, LocalDate entrada, LocalDate saida) {
        /** O dia da saída conta: o rótulo do bloco só muda no dia seguinte. */
        boolean em(LocalDate dia) {
            return !dia.isBefore(entrada) && (saida == null || !dia.isAfter(saida));
        }
    }

    private record Bloco(boolean federacao, List<Membro> membros) {
        List<String> partidos(LocalDate dia) {
            return membros.stream().filter(m -> m.em(dia)).map(Membro::partido).distinct().toList();
        }
    }

    private final List<Bloco> blocos = new ArrayList<>();
    private final Map<String, List<String>> conhecidos = new HashMap<>();

    /**
     * Recusa a página de erro e a lista sem bloco antes que entrem no cache. A composição é dado complementar: uma cópia
     * ilegível não pode derrubar a normalização da Câmara.
     */
    static void conferir(Path baixado) throws IOException {
        BlocosDaCamara lidos = new BlocosDaCamara();
        try {
            lidos.ler(baixado);
        } catch (RuntimeException e) {
            throw new IOException("a resposta não é a lista de blocos da Câmara", e);
        }
        if (lidos.blocos.isEmpty()) {
            throw new IOException("a resposta não traz nenhum bloco");
        }
    }

    /** Lê a resposta de ObterPartidosBlocoCD para uma legislatura. */
    void ler(Path arquivo) {
        try (InputStream entrada = Json.abrir(arquivo)) {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newDefaultInstance();
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            NodeList lidos = fabrica.newDocumentBuilder().parse(entrada).getElementsByTagName("bloco");
            for (int i = 0; i < lidos.getLength(); i++) {
                Element bloco = (Element) lidos.item(i);
                List<Membro> membros = new ArrayList<>();
                NodeList partidos = bloco.getElementsByTagName("partido");
                for (int j = 0; j < partidos.getLength(); j++) {
                    Element p = (Element) partidos.item(j);
                    LocalDate entradaNoBloco = Objects.requireNonNull(data(texto(p, "dataAdesaoPartido")), "partido sem data de entrada no bloco");
                    membros.add(new Membro(texto(p, "siglaPartido"), entradaNoBloco, data(texto(p, "dataDesligamentoPartido"))));
                }
                blocos.add(new Bloco(FEDERACAO.equals(texto(bloco, "codTipoBloco")), membros));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (SAXException | ParserConfigurationException e) {
            throw new IllegalStateException("blocos da Câmara ilegíveis em " + arquivo.getFileName() + ": " + e.getMessage(), e);
        }
    }

    /**
     * Partidos do bloco que orientou com este rótulo na data, em ordem alfabética. Vazio quando o rótulo não é de bloco, e
     * quando nenhum bloco da data serve, ou mais de um.
     */
    List<String> partidos(String rotulo, LocalDate dia) {
        return conhecidos.computeIfAbsent(dia + " " + rotulo, k -> procurar(rotulo, dia));
    }

    private List<String> procurar(String rotulo, LocalDate dia) {
        List<String> pedacos = PEDACO.matcher(rotulo.replaceFirst("^Bl ", "")).results().map(MatchResult::group).map(Texto::normalizarNome).toList();
        if (pedacos.size() < 2) {
            return List.of();
        }
        List<Set<String>> servem = new ArrayList<>();
        for (Bloco bloco : blocos) {
            if (bloco.federacao()) {
                continue;
            }
            List<String> doBloco = bloco.partidos(dia);
            Set<String> citados = citados(pedacos, doBloco, dia);
            if (!citados.isEmpty()) {
                // Sem as reticências, o rótulo traz o nome completo, e quem ele não cita está fora.
                if (rotulo.endsWith("...")) {
                    citados.addAll(doBloco);
                }
                servem.add(citados);
            }
        }
        return servem.size() == 1 ? servem.getFirst().stream().sorted(Comparator.comparing(Texto::normalizarNome)).toList() : List.of();
    }

    /** Partidos que o rótulo cita, com os da federação citada. Vazio se algum pedaço não é de partido do bloco. */
    private Set<String> citados(List<String> pedacos, List<String> doBloco, LocalDate dia) {
        Set<String> citados = new LinkedHashSet<>();
        List<String> daFederacao = List.of();
        boolean depoisDeFdr = false;
        for (String pedaco : pedacos) {
            if (pedaco.equals("FDR")) {
                depoisDeFdr = true;
                continue;
            }
            if (depoisDeFdr) {
                depoisDeFdr = false;
                daFederacao = federacaoDe(pedaco, dia);
                citados.addAll(daFederacao);
            }
            if (partido(pedaco, daFederacao) != null) {
                continue;
            }
            String partido = partido(pedaco, doBloco);
            if (partido == null) {
                return Set.of();
            }
            citados.add(partido);
        }
        return citados;
    }

    private List<String> federacaoDe(String pedaco, LocalDate dia) {
        for (Bloco bloco : blocos) {
            if (bloco.federacao() && partido(pedaco, bloco.partidos(dia)) != null) {
                return bloco.partidos(dia);
            }
        }
        return List.of();
    }

    /** Partido com esta sigla ou, na falta, o único que começa assim. */
    private static String partido(String pedaco, List<String> partidos) {
        String sigla = APELIDOS.getOrDefault(pedaco, pedaco);
        List<String> comEsseComeco = partidos.stream().filter(p -> Orientacao.chave(p).startsWith(sigla)).toList();
        for (String p : comEsseComeco) {
            if (Orientacao.chave(p).equals(sigla)) {
                return p;
            }
        }
        return comEsseComeco.size() == 1 ? comEsseComeco.getFirst() : null;
    }

    private static String texto(Element pai, String nome) {
        return pai.getElementsByTagName(nome).item(0).getTextContent().strip();
    }

    private static LocalDate data(String texto) {
        return texto.isEmpty() ? null : LocalDate.parse(texto, DATA);
    }
}
