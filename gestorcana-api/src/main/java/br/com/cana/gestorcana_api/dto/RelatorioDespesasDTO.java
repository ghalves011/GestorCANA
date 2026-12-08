package br.com.cana.gestorcana_api.dto;

import br.com.cana.gestorcana_api.entity.TipoDespesa;

import java.math.BigDecimal;
import java.util.List;

/**
 * Relatório de despesas (RF17, RF18, RF19).
 *
 * periodo    : "MES", "ANO" ou "GERAL" (o mês/ano civil da data da despesa, RN09).
 * ano, mes   : preenchidos conforme o período (nulos no GERAL; mes nulo no ANO).
 * descricao  : "Novembro/2026", "2026" ou "Geral".
 * tipo       : o filtro de tipo; nulo = todos.
 * despesas   : em ordem cronológica (a mais antiga primeiro), como no Excel. As telas
 *              invertem para mostrar da mais recente para a mais antiga.
 * subtotais  : um por tipo que tem despesa no período (RF18), do maior para o menor.
 * total      : soma no banco (RNF02); é sempre a soma das despesas listadas.
 */
public record RelatorioDespesasDTO(
        String periodo,
        Integer ano,
        Integer mes,
        String descricao,
        TipoDespesa tipo,
        String tipoRotulo,
        List<DespesaDTO> despesas,
        List<SubtotalTipoDespesaDTO> subtotais,
        long quantidade,
        BigDecimal total
) {

    /** Subtotal de um tipo no período: "Manutenção do campo: R$ 1.060,00". */
    public record SubtotalTipoDespesaDTO(
            TipoDespesa tipo,
            String tipoRotulo,
            long quantidade,
            BigDecimal total
    ) {
    }
}
