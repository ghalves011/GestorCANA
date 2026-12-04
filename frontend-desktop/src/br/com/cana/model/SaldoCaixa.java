package br.com.cana.model;

import java.math.BigDecimal;

/**
 * Saldo em caixa como a API devolve (GET /caixa/saldo, RF20).
 * Acumulado desde o início, em todas as temporadas. Dinheiro sempre em BigDecimal (RNF11).
 */
public class SaldoCaixa {

    private BigDecimal totalEntradas;
    private BigDecimal totalSaidas;
    private BigDecimal saldo;
    private boolean negativo;

    public SaldoCaixa() {
    }

    public BigDecimal getTotalEntradas() { return totalEntradas; }
    public BigDecimal getTotalSaidas() { return totalSaidas; }
    public BigDecimal getSaldo() { return saldo; }
    public boolean isNegativo() { return negativo; }
}
