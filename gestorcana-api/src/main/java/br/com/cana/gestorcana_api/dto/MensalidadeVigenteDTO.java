package br.com.cana.gestorcana_api.dto;

import br.com.cana.gestorcana_api.entity.ValorMensalidade;

import java.math.BigDecimal;

/**
 * Resposta do GET /mensalidade/vigente (rota aberta): só o valor e desde quando ele vale.
 * Nada pessoal aqui.
 */
public record MensalidadeVigenteDTO(BigDecimal valor, int anoInicio, int mesInicio) {

    public static MensalidadeVigenteDTO de(ValorMensalidade v) {
        return new MensalidadeVigenteDTO(v.getValor(), v.getAno(), v.getMesInicio());
    }
}
