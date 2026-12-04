package br.com.cana.gestorcana_api.dto;

import java.math.BigDecimal;

/**
 * Saldo em caixa acumulado desde o início, em todas as temporadas (RF20, RN10).
 * saldo = entradas (contribuições PAGO e D.M) - saídas (total das despesas).
 * Pode ser negativo; "negativo" avisa as telas para mostrar em vermelho.
 */
public record SaldoCaixaDTO(
        BigDecimal totalEntradas,
        BigDecimal totalSaidas,
        BigDecimal saldo,
        boolean negativo
) {
}
