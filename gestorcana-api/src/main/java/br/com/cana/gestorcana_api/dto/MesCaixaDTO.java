package br.com.cana.gestorcana_api.dto;

import java.math.BigDecimal;

/**
 * Uma linha do resumo anual do caixa (RF21), em regime de caixa.
 * saldoAcumulado = saldo até o fim deste mês, contando desde o início de tudo.
 */
public record MesCaixaDTO(
        int mes,
        String nomeMes,
        BigDecimal entradas,
        BigDecimal saidas,
        BigDecimal saldoMes,
        BigDecimal saldoAcumulado
) {
}
