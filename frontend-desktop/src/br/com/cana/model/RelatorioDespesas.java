package br.com.cana.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Relatório de despesas como a API devolve (GET /relatorios/despesas, RF17-RF19).
 * As despesas vêm em ordem de data; o total e os subtotais por tipo são somados no banco.
 */
public class RelatorioDespesas {

    private String periodo;   // "MES", "ANO" ou "GERAL"
    private Integer ano;
    private Integer mes;
    private String descricao; // "Novembro/2026", "2026" ou "Geral"
    private String tipo;      // nulo = todos os tipos
    private String tipoRotulo;
    private List<Despesa> despesas = new ArrayList<>();
    private List<Subtotal> subtotais = new ArrayList<>();
    private long quantidade;
    private BigDecimal total;

    public RelatorioDespesas() {
    }

    public String getPeriodo() { return periodo; }
    public Integer getAno() { return ano; }
    public Integer getMes() { return mes; }
    public String getDescricao() { return descricao; }
    public String getTipo() { return tipo; }
    public String getTipoRotulo() { return tipoRotulo; }
    public List<Despesa> getDespesas() { return despesas != null ? despesas : new ArrayList<>(); }
    public List<Subtotal> getSubtotais() { return subtotais != null ? subtotais : new ArrayList<>(); }
    public long getQuantidade() { return quantidade; }
    public BigDecimal getTotal() { return total != null ? total : BigDecimal.ZERO; }

    /** Subtotal de um tipo no período (RF18). */
    public static class Subtotal {
        private String tipo;
        private String tipoRotulo;
        private long quantidade;
        private BigDecimal total;

        public Subtotal() {
        }

        public String getTipo() { return tipo; }
        public String getTipoRotulo() { return tipoRotulo; }
        public long getQuantidade() { return quantidade; }
        public BigDecimal getTotal() { return total != null ? total : BigDecimal.ZERO; }
    }
}
