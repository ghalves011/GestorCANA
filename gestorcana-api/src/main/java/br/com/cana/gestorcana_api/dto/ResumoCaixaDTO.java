package br.com.cana.gestorcana_api.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resumo anual do caixa (RF21): os 12 meses do ano e o total do ano.
 *
 * saldoAnterior : saldo acumulado até 31/12 do ano anterior.
 * saldoFinal    : saldo acumulado até 31/12 do ano (= saldoAnterior + saldoAno).
 */
public record ResumoCaixaDTO(
        int ano,
        BigDecimal saldoAnterior,
        List<MesCaixaDTO> meses,
        BigDecimal totalEntradas,
        BigDecimal totalSaidas,
        BigDecimal saldoAno,
        BigDecimal saldoFinal
) {
}
