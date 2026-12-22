package etl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

/**
 * Bloqueio de dado pessoal: CPF, telefone e e-mail nunca saem publicados.
 * Vale mesmo quando a fonte oficial expõe o dado (política editorial).
 * Todo texto é avaliado como vai ser publicado, sem o caractere invisível que a gravação tira (ADR-0171): um espaço
 * de largura zero no meio do CPF não esconde o CPF.
 */
public final class Guarda {

    static final Pattern CPF = Pattern.compile("(?<![0-9])[0-9]{3}\\.?[0-9]{3}\\.?[0-9]{3}-?[0-9]{2}(?![0-9])");
    static final Pattern TELEFONE = Pattern.compile(
            "(?<![0-9])(\\+55\\s?)?(\\(\\s?[0-9]{2}\\s?\\)|[0-9]{2})[\\s-]?9?[0-9]{4}-[0-9]{4}(?![0-9])");
    static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");

    /**
     * CPF no nome de MEI, inteiro, sem o zero da frente ou cortado pelo tamanho do campo na fonte. Os nove primeiros algarismos
     * bastam para calcular os dois últimos. No fim do nome, sai também o corte de sete ou oito. Com zeros a mais na frente ou
     * algarismo repetido, a sequência chega a 13.
     */
    private static final Pattern CPF_NO_NOME = Pattern.compile(
            "(?<![0-9.])[0-9]{3}\\.?[0-9]{3}\\.?[0-9]{3}-?[0-9]{0,4}(?![0-9])|(?<![0-9])[0-9]{7,8}\\s*$");

    /** Em ordem fixa: o motivo que vai para o relatório é o primeiro, e não pode mudar de uma execução para outra. */
    private static final Map<String, Pattern> PADROES = new LinkedHashMap<>();

    static {
        PADROES.put("CPF", CPF);
        PADROES.put("telefone", TELEFONE);
        PADROES.put("e-mail", EMAIL);
    }

    /** Campos de identificador oficial: sequências numéricas que não são CPF nem telefone. */
    private static final List<String> CAMPOS_IGNORADOS = List.of(
            "id", "id_fonte", "votacao_id", "politico_id", "fornecedor_cnpj", "documento_numero", "numero", "caminho", "plano_de_governo_arquivo");

    private Guarda() {
    }

    /** Remove do nome do fornecedor a sequência de 11 dígitos (CPF no nome de MEI). */
    public static String semCpf(String texto) {
        if (texto == null) {
            return null;
        }
        return Texto.vazioParaNulo(CPF.matcher(Texto.semInvisiveis(texto)).replaceAll("").replaceAll("\\s{2,}", " "));
    }

    /** Nome de fornecedor sem CPF, também o cortado. O CNPJ, de 14 algarismos, e a raiz dele no começo do nome ficam. */
    public static String nomeDeFornecedor(String bruto) {
        if (bruto == null) {
            return null;
        }
        String nome = Texto.semInvisiveis(bruto);
        String limpo = CPF_NO_NOME.matcher(nome).replaceAll("");
        if (limpo.equals(nome)) {
            return nome;
        }
        // Sem a primeira sequência, outra pode ficar no fim. O resultado tem de passar inteiro pela guarda da publicação.
        return nomeDeFornecedor(Texto.vazioParaNulo(limpo.replaceAll("\\s{2,}", " ").replaceAll("[\\s:/-]+$", "")));
    }

    /**
     * Número do documento, ou null quando é um CPF. No aluguel e na diária, a fonte às vezes põe ali o CPF de quem recebeu, com ou
     * sem zeros na frente. Um número de recibo que por acaso passe na conta dos dígitos também sai.
     */
    public static String numeroDeDocumento(String bruto) {
        if (bruto == null) {
            return null;
        }
        String numero = Texto.semInvisiveis(bruto);
        String algarismos = numero.replaceAll("[^0-9]", "");
        int zeros = algarismos.length() - 11;
        boolean cpf = zeros >= 0 && zeros <= 3 && algarismos.substring(0, zeros).matches("0*") && Texto.cpfValido(algarismos.substring(zeros))
                && !Texto.cnpjValido(algarismos);
        return cpf || CPF.matcher(numero).results().anyMatch(m -> Texto.cpfValido(m.group().replaceAll("[^0-9]", ""))) ? null : numero;
    }

    /** Remove CPF, telefone e e-mail do texto oficial mantendo o restante legível. */
    public static String sanitizar(String texto) {
        if (texto == null) {
            return null;
        }
        String limpo = CPF.matcher(Texto.semInvisiveis(texto)).replaceAll("");
        limpo = TELEFONE.matcher(limpo).replaceAll("");
        limpo = EMAIL.matcher(limpo).replaceAll("");
        return Texto.vazioParaNulo(limpo.replaceAll("\\s{2,}", " "));
    }

    /** Lista os campos de texto que casam com algum padrão bloqueado. Não devolve o trecho. */
    public static List<String> violacoes(JsonNode no) {
        List<String> achados = new ArrayList<>();
        varrer(no, "", achados);
        return achados;
    }

    public static List<String> violacoes(String bruto) {
        List<String> achados = new ArrayList<>();
        String texto = Texto.semInvisiveis(bruto);
        PADROES.forEach((nome, padrao) -> {
            if (texto != null && padrao.matcher(texto).find()) {
                achados.add(nome);
            }
        });
        return achados;
    }

    private static void varrer(JsonNode no, String caminho, List<String> achados) {
        if (no.isObject()) {
            for (var campo : no.properties()) {
                varrer(campo.getValue(), caminho + "/" + campo.getKey(), achados);
            }
        } else if (no.isArray()) {
            int i = 0;
            for (JsonNode item : no) {
                varrer(item, caminho + "/" + i++, achados);
            }
        } else if (no.isString()) {
            String campo = caminho.substring(caminho.lastIndexOf('/') + 1);
            String valor = Texto.semInvisiveis(no.stringValue());
            boolean url = valor.startsWith("http://") || valor.startsWith("https://");
            boolean identificador = CAMPOS_IGNORADOS.contains(campo);
            for (String tipo : violacoes(valor)) {
                // Identificador oficial e URL têm sequências numéricas que lembram CPF e telefone; e-mail vale sempre.
                if (tipo.equals("e-mail") || !(identificador || url)) {
                    achados.add(tipo + " em " + caminho);
                }
            }
            // Segunda barreira do registro de despesa: o adaptador que não passar por ele não publica o CPF (ADR-0160).
            String cpf = "CPF em " + caminho;
            boolean naDespesa = campo.equals("documento_numero") && numeroDeDocumento(valor) == null
                    || campo.equals("fornecedor_nome") && !valor.equals(nomeDeFornecedor(valor));
            if (naDespesa && !achados.contains(cpf)) {
                achados.add(cpf);
            }
        }
    }
}
