package etl;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.zip.GZIPOutputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;

/** Leitura em fluxo de XML plano das fontes oficiais: uma lista de registros, cada um com campos de texto. */
public final class Xml {

    private Xml() {
    }

    private interface Uso {
        void usar(Map<String, String> registro) throws XMLStreamException;
    }

    /**
     * Percorre os registros como mapa campo → texto, sem carregar o arquivo. Campo vazio vem como texto vazio.
     * Campo que tem elementos dentro (uma lista) fica fora do mapa.
     */
    public static void paraCada(InputStream entrada, String registro, Consumer<Map<String, String>> acao) throws IOException {
        try {
            percorrer(entrada, registro, acao::accept);
        } catch (XMLStreamException e) {
            throw new IOException("XML ilegível: " + e.getMessage(), e);
        }
    }

    /** Como paraCada, abrindo o arquivo. O que termina em .gz é descompactado. */
    public static void paraCada(Path arquivo, String registro, Consumer<Map<String, String>> acao) throws IOException {
        try (InputStream entrada = Json.abrir(arquivo)) {
            paraCada(entrada, registro, acao);
        }
    }

    /**
     * Grava em destino, com gzip, o que o recorte devolve de cada registro: null tira o registro, e o mapa devolvido diz
     * os campos que ficam (campo com valor null não é gravado). Do arquivo grande, o cache guarda só a parte usada, sem o
     * dado pessoal que o recorte tirar. Devolve quantos registros ficaram.
     *
     * Recorte sem nenhum registro é falha, e o destino fica como estava: o arquivo veio vazio ou a fonte mudou o nome
     * dos elementos. A cópia anterior segue valendo, em vez de o dado sumir sem aviso.
     */
    public static int recortar(Path origem, Path destino, String raiz, String registro,
                               UnaryOperator<Map<String, String>> recorte) throws IOException {
        Files.createDirectories(destino.getParent());
        Path temporario = destino.resolveSibling(destino.getFileName() + ".parcial");
        int[] mantidos = {0};
        try {
            try (InputStream entrada = Json.abrir(origem);
                 OutputStream saida = new GZIPOutputStream(Files.newOutputStream(temporario), 1 << 16)) {
                XMLStreamWriter escritor = XMLOutputFactory.newDefaultFactory().createXMLStreamWriter(saida, "UTF-8");
                escritor.writeStartDocument("UTF-8", "1.0");
                escritor.writeStartElement(raiz);
                percorrer(entrada, registro, lido -> {
                    Map<String, String> fica = recorte.apply(lido);
                    if (fica == null) {
                        return;
                    }
                    escritor.writeStartElement(registro);
                    for (Map.Entry<String, String> campo : fica.entrySet()) {
                        if (campo.getValue() != null) {
                            escritor.writeStartElement(campo.getKey());
                            escritor.writeCharacters(campo.getValue());
                            escritor.writeEndElement();
                        }
                    }
                    escritor.writeEndElement();
                    mantidos[0]++;
                });
                escritor.writeEndElement();
                escritor.writeEndDocument();
                escritor.flush();
                escritor.close();
            } catch (XMLStreamException e) {
                throw new IOException("XML ilegível em " + origem.getFileName() + ": " + e.getMessage(), e);
            }
            if (mantidos[0] == 0) {
                throw new IOException("nenhum registro <" + registro + "> no recorte: arquivo vazio ou em outro formato");
            }
            Files.move(temporario, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporario);
        }
        return mantidos[0];
    }

    private static void percorrer(InputStream entrada, String registro, Uso uso) throws XMLStreamException {
        XMLInputFactory fabrica = XMLInputFactory.newDefaultFactory();
        fabrica.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        fabrica.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
        XMLStreamReader leitor = fabrica.createXMLStreamReader(entrada, "UTF-8");
        Map<String, String> atual = null;
        StringBuilder texto = new StringBuilder();
        // Profundidade dentro do registro: 1 é campo do registro; acima disso, elemento dentro de um campo.
        int nivel = 0;
        boolean comElementos = false;
        while (leitor.hasNext()) {
            int evento = leitor.next();
            if (evento == XMLStreamConstants.START_ELEMENT) {
                if (atual == null) {
                    if (registro.equals(leitor.getLocalName())) {
                        atual = new LinkedHashMap<>();
                        nivel = 0;
                    }
                } else if (++nivel == 1) {
                    texto.setLength(0);
                    comElementos = false;
                } else {
                    comElementos = true;
                }
            } else if (evento == XMLStreamConstants.CHARACTERS || evento == XMLStreamConstants.CDATA) {
                if (atual != null && nivel == 1) {
                    texto.append(leitor.getText());
                }
            } else if (evento == XMLStreamConstants.END_ELEMENT && atual != null) {
                if (nivel == 0) {
                    uso.usar(atual);
                    atual = null;
                } else {
                    if (nivel == 1 && !comElementos) {
                        atual.put(leitor.getLocalName(), texto.toString().strip());
                    }
                    nivel--;
                }
            }
        }
        leitor.close();
    }
}
