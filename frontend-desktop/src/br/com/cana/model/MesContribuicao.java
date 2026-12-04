package br.com.cana.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Um mês da matriz detalhada (GET /contribuicoes/detalhada).
 * situacao: "PENDENTE", "PAGO" ou "DM".
 */
public class MesContribuicao {

    public static final String PENDENTE = "PENDENTE";
    public static final String PAGO = "PAGO";
    public static final String DM = "DM";

    private int mes;
    private String situacao;
    private BigDecimal mensalidade;
    private BigDecimal desconto;
    private BigDecimal valorDevido;
    private BigDecimal valor;
    private LocalDate dataPagamento;
    private boolean divida;
    private boolean descontoIntegral;

    /** Linha da matriz: jogador + 12 meses (null = mês sem cobrança gerada). */
    public static class Linha {
        public Integer jogadorId;
        /** Nome de exibição padrão da API (apelido, ou o nome se não houver apelido). */
        public String nome;
        public String apelido;
        public String nomeCompleto;
        public List<MesContribuicao> meses;

        /** Apelido; sem apelido, o nome. */
        public String apelidoOuNome() {
            if (apelido != null && !apelido.isBlank()) return apelido.trim();
            return nomeOuApelido();
        }

        /** Nome completo; se a API não mandar (versão antiga), o nome de exibição. */
        public String nomeOuApelido() {
            if (nomeCompleto != null && !nomeCompleto.isBlank()) return nomeCompleto.trim();
            return nome != null ? nome.trim() : "Jogador " + jogadorId;
        }
    }

    public boolean isPendente() { return PENDENTE.equals(situacao); }
    public boolean isPago() { return PAGO.equals(situacao); }
    public boolean isDm() { return DM.equals(situacao); }
    public boolean temDesconto() { return desconto != null && desconto.signum() > 0; }

    public int getMes() { return mes; }
    public String getSituacao() { return situacao; }
    public BigDecimal getMensalidade() { return mensalidade; }
    public BigDecimal getDesconto() { return desconto != null ? desconto : BigDecimal.ZERO; }
    public BigDecimal getValorDevido() { return valorDevido; }
    public BigDecimal getValor() { return valor; }
    public LocalDate getDataPagamento() { return dataPagamento; }
    public boolean isDivida() { return divida; }
    public boolean isDescontoIntegral() { return descontoIntegral; }
}
