package br.com.cana.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Resumo anual do caixa como a API devolve (GET /caixa/resumo?ano=, RF21): a entrada conta no
 * mês de referência da mensalidade (não na data do pagamento) e a saída na data da despesa.
 */
public class ResumoCaixa {

    private int ano;
    private BigDecimal saldoAnterior;
    private List<Mes> meses = new ArrayList<>();
    private BigDecimal totalEntradas;
    private BigDecimal totalSaidas;
    private BigDecimal saldoAno;
    private BigDecimal saldoFinal;

    public ResumoCaixa() {
    }

    public int getAno() { return ano; }
    public BigDecimal getSaldoAnterior() { return saldoAnterior; }
    public List<Mes> getMeses() { return meses != null ? meses : new ArrayList<>(); }
    public BigDecimal getTotalEntradas() { return totalEntradas; }
    public BigDecimal getTotalSaidas() { return totalSaidas; }
    public BigDecimal getSaldoAno() { return saldoAno; }
    public BigDecimal getSaldoFinal() { return saldoFinal; }

    /** Uma linha do resumo. saldoAcumulado = saldo até o fim do mês, desde o início de tudo. */
    public static class Mes {
        private int mes;
        private String nomeMes;
        private BigDecimal entradas;
        private BigDecimal saidas;
        private BigDecimal saldoMes;
        private BigDecimal saldoAcumulado;

        public Mes() {
        }

        public int getMes() { return mes; }
        public String getNomeMes() { return nomeMes; }
        public BigDecimal getEntradas() { return entradas; }
        public BigDecimal getSaidas() { return saidas; }
        public BigDecimal getSaldoMes() { return saldoMes; }
        public BigDecimal getSaldoAcumulado() { return saldoAcumulado; }
    }
}
