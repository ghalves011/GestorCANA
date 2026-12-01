package br.com.cana.gestorcana_api.dto;

import br.com.cana.gestorcana_api.entity.TipoDespesa;

/** Item de GET /despesas/tipos: o valor gravado e o rótulo mostrado no combo. */
public record TipoDespesaDTO(String valor, String rotulo) {

    public static TipoDespesaDTO de(TipoDespesa tipo) {
        return new TipoDespesaDTO(tipo.name(), tipo.getRotulo());
    }
}
