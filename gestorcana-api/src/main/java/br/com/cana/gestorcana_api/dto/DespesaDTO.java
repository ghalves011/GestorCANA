package br.com.cana.gestorcana_api.dto;

import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.TipoDespesa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Saída de /despesas. Já traz o total calculado (RF16) e o rótulo do tipo,
 * para as telas não repetirem a conta nem a lista de tipos.
 */
public record DespesaDTO(
        Integer id,
        String nome,
        String descricao,
        LocalDate data,
        TipoDespesa tipo,
        String tipoRotulo,
        Integer quantidade,
        BigDecimal valorUnitario,
        BigDecimal total,
        LocalDateTime criadoEm,
        LocalDateTime atualizadoEm
) {

    public static DespesaDTO de(Despesa d) {
        return new DespesaDTO(
                d.getId(),
                d.getNome(),
                d.getDescricao(),
                d.getData(),
                d.getTipo(),
                d.getTipo() != null ? d.getTipo().getRotulo() : null,
                d.getQuantidade(),
                d.getValorUnitario(),
                d.calcularTotal(),
                d.getCriadoEm(),
                d.getAtualizadoEm());
    }
}
