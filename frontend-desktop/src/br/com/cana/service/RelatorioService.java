package br.com.cana.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import br.com.cana.model.RelatorioDespesas;
import br.com.cana.model.RelatorioInadimplentes;

/**
 * Relatórios financeiros vindos da API: despesas (RF17-RF19) e inadimplentes, e os
 * endereços dos .xlsx. Todas as rotas exigem a chave de acesso, inclusive as consultas;
 * o ApiClient já envia o cabeçalho. Os erros vêm no formato das despesas:
 * use DespesaService.mensagemDeErro(ex).
 */
public class RelatorioService {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    // A mensalidade vence no dia 10 (RN18): o mês atual só conta como vencido a partir do dia 11
    private static final int DIA_VENCIMENTO = 10;

    private RelatorioService() {
    }

    // --- Despesas ---

    /** GET /relatorios/despesas. ano nulo = geral; mes nulo = ano inteiro; tipo nulo = todos. */
    public static RelatorioDespesas despesas(Integer ano, Integer mes, String tipo) throws Exception {
        String json = ApiClient.getOuFalha("/relatorios/despesas" + filtrosDespesas(ano, mes, tipo));
        return ApiClient.GSON.fromJson(json, RelatorioDespesas.class);
    }

    /** Endereço do .xlsx com os mesmos filtros da tela. */
    public static String urlExcelDespesas(Integer ano, Integer mes, String tipo) {
        return "/relatorios/despesas/excel" + filtrosDespesas(ano, mes, tipo);
    }

    /** O nome que a API dá ao arquivo (usado se o cabeçalho não vier). */
    public static String nomeExcelDespesas(Integer ano, Integer mes) {
        if (ano == null) {
            return "Despesas_geral.xlsx";
        }
        return mes == null ? "Despesas_" + ano + ".xlsx" : String.format("Despesas_%04d-%02d.xlsx", ano, mes);
    }

    private static String filtrosDespesas(Integer ano, Integer mes, String tipo) {
        StringBuilder sb = new StringBuilder();
        if (ano != null) {
            sb.append("&ano=").append(ano);
            if (mes != null) {
                sb.append("&mes=").append(mes);
            }
        }
        if (tipo != null && !tipo.isBlank()) {
            sb.append("&tipo=").append(tipo);
        }
        return sb.length() == 0 ? "" : "?" + sb.substring(1);
    }

    // --- Inadimplentes ---

    /** GET /relatorios/inadimplentes?ano=&ateMes= */
    public static RelatorioInadimplentes inadimplentes(int ano, int ateMes) throws Exception {
        String json = ApiClient.getOuFalha("/relatorios/inadimplentes?ano=" + ano + "&ateMes=" + ateMes);
        return ApiClient.GSON.fromJson(json, RelatorioInadimplentes.class);
    }

    public static String urlExcelInadimplentes(int ano, int ateMes) {
        return "/relatorios/inadimplentes/excel?ano=" + ano + "&ateMes=" + ateMes;
    }

    public static String nomeExcelInadimplentes(int ano, int ateMes) {
        return String.format("Inadimplentes_ate_%04d-%02d.xlsx", ano, ateMes);
    }

    /**
     * Último mês já vencido, no fuso de São Paulo (mesma regra da API):
     * no dia 08/12 é novembro; no dia 11/12, já é dezembro.
     */
    public static YearMonth ultimoMesVencido() {
        LocalDate hoje = LocalDate.now(FUSO_BRASIL);
        YearMonth atual = YearMonth.from(hoje);
        return hoje.getDayOfMonth() > DIA_VENCIMENTO ? atual : atual.minusMonths(1);
    }

    // --- Caixa ---

    public static String urlExcelCaixa(int ano) {
        return "/caixa/resumo/excel?ano=" + ano;
    }

    public static String nomeExcelCaixa(int ano) {
        return "Caixa_" + ano + ".xlsx";
    }
}
