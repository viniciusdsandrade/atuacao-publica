package etl;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Frescor do dado publicado, por fonte e bloco (ADR-0117). A coleta sai "ok" com o dado parado quando a fonte deixa de
 * publicar ou muda o formato e o adaptador deixa de entender. O publish mede o que saiu, compara com a história da própria
 * fonte e com a publicação anterior, e grava os avisos em _meta/frescor.json, que o alerta lê.
 */
final class Frescor {

    static final String PARADO = "parado";
    static final String DATAS = "datas_impossiveis";
    static final String NOMES = "nomes_sem_perfil";
    static final String ENCOLHEU = "encolheu";
    static final String ESVAZIOU = "campo_esvaziou";

    /** Dias sem registro novo que nunca avisam. A despesa sai com até três meses de atraso na fonte. */
    private static final int PISO = 45;
    private static final int PISO_DESPESAS = 120;
    /** Dias além do maior intervalo já visto entre duas datas da fonte. */
    private static final int FOLGA = 15;
    private static final int ANOS_DE_HISTORIA = 3;
    /** Anos entre a data do documento e o mês de referência da despesa. Acima disso, a data é erro de digitação da fonte. */
    private static final int ANOS_DE_DIFERENCA = 5;
    /** Dias depois da captura em que a data ainda vale. A fonte põe no protocolo do fim de semana e do recesso a data da volta. */
    private static final int DIAS_A_FRENTE = 60;
    /** Na despesa, o dia de diferença é do fuso: a fonte conta no dela, e a captura é em UTC. */
    private static final int DIAS_A_FRENTE_DESPESAS = 1;
    private static final int MINIMO_DE_DATAS = 10;
    private static final int MINIMO_DE_NOMES = 30;
    private static final int PONTOS_A_MAIS = 25;
    private static final int MINIMO_PARA_ENCOLHER = 100;
    /** Registros com o campo preenchido na publicação anterior, para o aviso de campo que esvaziou (ADR-0129). */
    private static final int MINIMO_PARA_ESVAZIAR = 100;

    /** O que saiu de uma fonte num bloco. O bloco que sumiu fica com zero registro, só na publicação em que sumiu. */
    record Linha(String fonteId, String bloco, int registros, Integer registrosAntes, LocalDate ultimaData, Integer diasSemRegistro,
                 Integer limiteDias, int datasImpossiveis, Integer semPerfilRecente, Integer semPerfilAntes,
                 Map<String, Integer> preenchidos, List<Esvaziado> camposEsvaziados, List<String> avisos) {
    }

    /** Campo que passou a vir vazio em parte dos registros: preenchido em tantos registros antes e agora. */
    record Esvaziado(String campo, int registrosAntes, int preenchidosAntes, int registros, int preenchidos) {
    }

    /** O que a publicação anterior gravou de uma fonte e bloco. */
    record Anterior(int registros, Map<String, Integer> preenchidos) {
    }

    private static final class Contagem {
        private int registros;
        private int impossiveis;
        private final TreeSet<LocalDate> datas = new TreeSet<>();
        private final Map<String, Integer> preenchidos = new TreeMap<>();
    }

    private final LocalDate hoje;
    private final Map<String, Contagem> porChave = new TreeMap<>();

    Frescor(LocalDate hoje) {
        this.hoje = hoje;
    }

    /**
     * Conta os registros de um perfil. A despesa e a proposição de data impossível perdem a data: elas têm o mês e o ano de
     * referência. Nos outros blocos, a data fica como a fonte escreveu e entra na contagem.
     */
    void contar(String bloco, List<JsonNode> registros) {
        String campo = Publicador.CAMPO_DATA.get(bloco);
        if (campo == null) {
            return;
        }
        boolean despesa = bloco.equals("despesas");
        for (JsonNode r : registros) {
            String fonteId = Json.texto(r, "fonte_id");
            if (fonteId == null) {
                continue;
            }
            Contagem c = porChave.computeIfAbsent(chave(fonteId, bloco), k -> new Contagem());
            c.registros++;
            for (var valor : r.properties()) {
                if (preenchido(valor.getValue())) {
                    c.preenchidos.merge(valor.getKey(), 1, Integer::sum);
                }
            }
            LocalDate data = data(Json.texto(r, campo));
            if (data != null && impossivel(bloco, data, r)) {
                c.impossiveis++;
                data = null;
                if ((despesa || bloco.equals("proposicoes")) && r instanceof ObjectNode registro) {
                    registro.putNull(campo);
                }
            }
            if (data == null && despesa) {
                data = data(String.format(Locale.ROOT, "%04d-%02d-01", r.path("ano").asInt(), r.path("mes").asInt()));
            }
            if (data != null && !data.isAfter(hoje)) {
                c.datas.add(data);
            }
        }
    }

    private static boolean preenchido(JsonNode valor) {
        if (valor == null || valor.isNull()) {
            return false;
        }
        if (valor.isString()) {
            return !valor.asString().isBlank();
        }
        return !valor.isContainer() || !valor.isEmpty();
    }

    /** Data muito depois da captura ou, na despesa, longe do mês de referência. */
    private static boolean impossivel(String bloco, LocalDate data, JsonNode registro) {
        // Evento e compromisso podem estar marcados para qualquer dia.
        if (bloco.equals("eventos") || bloco.equals("agenda_oficial")) {
            return false;
        }
        boolean despesa = bloco.equals("despesas");
        LocalDate captura = data(Json.texto(registro, "capturado_em"));
        return captura != null && data.isAfter(captura.plusDays(despesa ? DIAS_A_FRENTE_DESPESAS : DIAS_A_FRENTE))
                || despesa && Math.abs(data.getYear() - registro.path("ano").asInt()) > ANOS_DE_DIFERENCA;
    }

    /** Linhas por fonte e bloco, com os avisos. O mapa traz o que a publicação anterior gravou, por fonte e bloco. */
    List<Linha> linhas(List<Ligacao> ligacoes, Map<String, Anterior> anteriores) {
        Map<String, Ligacao> porLigacao = new HashMap<>();
        ligacoes.forEach(l -> porLigacao.put(chave(l.fonteId(), l.bloco()), l));
        anteriores.keySet().forEach(k -> porChave.computeIfAbsent(k, x -> new Contagem()));
        YearMonth mes = YearMonth.from(hoje);
        List<Linha> linhas = new ArrayList<>();
        for (var item : porChave.entrySet()) {
            Contagem c = item.getValue();
            String fonteId = item.getKey().substring(0, item.getKey().indexOf('|'));
            String bloco = item.getKey().substring(item.getKey().indexOf('|') + 1);
            Anterior anterior = anteriores.get(item.getKey());
            Integer registrosAntes = anterior == null ? null : anterior.registros();
            if (c.registros == 0 && registrosAntes != null && registrosAntes == 0) {
                continue;
            }
            List<String> avisos = new ArrayList<>();
            LocalDate ultima = c.datas.isEmpty() ? null : c.datas.last();
            Integer dias = ultima == null ? null : (int) ChronoUnit.DAYS.between(ultima, hoje);
            Integer limite = ultima == null ? null : limite(bloco, c.datas);
            if (ultima != null && dias > limite) {
                avisos.add(PARADO);
            }
            if (c.impossiveis >= MINIMO_DE_DATAS && c.impossiveis * 100L >= c.registros) {
                avisos.add(DATAS);
            }
            Ligacao ligacao = porLigacao.get(item.getKey());
            Integer recente = ligacao == null ? null : ligacao.semPerfil(mes.minusMonths(2), mes, MINIMO_DE_NOMES);
            Integer antes = ligacao == null ? null : ligacao.semPerfil(mes.minusMonths(14), mes.minusMonths(3), MINIMO_DE_NOMES);
            if (recente != null && antes != null && recente - antes >= PONTOS_A_MAIS) {
                avisos.add(NOMES);
            }
            if (registrosAntes != null && registrosAntes >= MINIMO_PARA_ENCOLHER && c.registros * 5L < registrosAntes * 4L) {
                avisos.add(ENCOLHEU);
            }
            List<Esvaziado> esvaziados = esvaziados(c, anterior);
            if (!esvaziados.isEmpty()) {
                avisos.add(ESVAZIOU);
            }
            linhas.add(new Linha(fonteId, bloco, c.registros, registrosAntes, ultima, dias, limite, c.impossiveis, recente, antes,
                    // Na ordem dos nomes: a cópia de Map.copyOf muda a ordem a cada execução, e o arquivo publicado mudava junto.
                    Collections.unmodifiableMap(new TreeMap<>(c.preenchidos)), esvaziados, List.copyOf(avisos)));
        }
        return linhas;
    }

    /**
     * Campos preenchidos numa parcela dos registros menor que quatro quintos da parcela da publicação anterior. A ALMT perdeu
     * a situação das proposições sem perder proposição, e nenhum aviso saiu (ADR-0124).
     */
    private static List<Esvaziado> esvaziados(Contagem c, Anterior anterior) {
        List<Esvaziado> esvaziados = new ArrayList<>();
        if (anterior == null || anterior.registros() == 0) {
            return esvaziados;
        }
        for (var campo : new TreeMap<>(anterior.preenchidos()).entrySet()) {
            int antes = campo.getValue();
            int agora = c.preenchidos.getOrDefault(campo.getKey(), 0);
            if (antes >= MINIMO_PARA_ESVAZIAR && agora * 5L * anterior.registros() < antes * 4L * c.registros) {
                esvaziados.add(new Esvaziado(campo.getKey(), anterior.registros(), antes, c.registros, agora));
            }
        }
        return esvaziados;
    }

    /** Dias sem registro novo que a fonte já passou nos últimos anos, com folga. */
    private static int limite(String bloco, TreeSet<LocalDate> datas) {
        LocalDate inicio = datas.last().minusYears(ANOS_DE_HISTORIA);
        long maior = 0;
        LocalDate anterior = null;
        for (LocalDate data : datas.tailSet(inicio)) {
            if (anterior != null) {
                maior = Math.max(maior, ChronoUnit.DAYS.between(anterior, data));
            }
            anterior = data;
        }
        return (int) Math.max(bloco.equals("despesas") ? PISO_DESPESAS : PISO, maior + FOLGA);
    }

    /**
     * O que a publicação anterior gravou, por fonte e bloco. Vazio na primeira publicação com o arquivo. O arquivo de antes do
     * ADR-0129 não tem os campos preenchidos: o aviso de campo que esvaziou começa na publicação seguinte.
     */
    static Map<String, Anterior> anteriores(Path arquivo) {
        Map<String, Anterior> anteriores = new HashMap<>();
        if (Files.exists(arquivo)) {
            for (JsonNode b : Json.ler(arquivo).path("blocos")) {
                Map<String, Integer> preenchidos = new TreeMap<>();
                for (var campo : b.path("preenchidos").properties()) {
                    preenchidos.put(campo.getKey(), campo.getValue().asInt());
                }
                anteriores.put(chave(Json.texto(b, "fonte_id"), Json.texto(b, "bloco")), new Anterior(b.path("registros").asInt(), preenchidos));
            }
        }
        return anteriores;
    }

    private static String chave(String fonteId, String bloco) {
        return fonteId + "|" + bloco;
    }

    private static LocalDate data(String texto) {
        if (texto == null || texto.length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(texto.substring(0, 10));
        } catch (DateTimeException e) {
            return null;
        }
    }
}
