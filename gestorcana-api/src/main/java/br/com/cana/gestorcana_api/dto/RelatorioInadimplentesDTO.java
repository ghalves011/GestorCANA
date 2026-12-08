package br.com.cana.gestorcana_api.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Relatório de inadimplentes: quem deve, quais meses e quanto.
 *
 * ateMes          : último mês considerado (sempre um mês já vencido, RN18).
 * referencia      : "Novembro/2026".
 * inadimplentes   : do maior para o menor total devido; no empate, pelo apelido.
 * totalDevido     : soma geral, feita no banco.
 */
public record RelatorioInadimplentesDTO(
        int ano,
        int ateMes,
        String referencia,
        List<InadimplenteDTO> inadimplentes,
        int quantidadeInadimplentes,
        BigDecimal totalDevido
) {
}
