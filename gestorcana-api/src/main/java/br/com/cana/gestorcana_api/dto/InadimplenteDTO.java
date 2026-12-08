package br.com.cana.gestorcana_api.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Um jogador com mensalidades vencidas e não pagas (uma linha do relatório de inadimplentes).
 * Também é a base da cobrança pelo WhatsApp (RF23): "meses" traz a dívida mês a mês.
 *
 * telefone        : o telefone principal do cadastro, "(19) 99999-9999"; nulo se estiver vazio.
 * mesesAbreviados : "Out, Nov".
 * totalDevido     : soma dos valores devidos (mensalidade - desconto), feita no banco.
 */
public record InadimplenteDTO(
        Integer jogadorId,
        String apelido,
        String nome,
        String telefone,
        List<MesDevidoDTO> meses,
        String mesesAbreviados,
        int quantidadeMeses,
        BigDecimal totalDevido
) {

    /** Um mês em aberto: valorDevido = mensalidade - desconto (sempre maior que zero). */
    public record MesDevidoDTO(
            int ano,
            int mes,
            String mesAbreviado,
            BigDecimal mensalidade,
            BigDecimal desconto,
            BigDecimal valorDevido
    ) {
    }
}
