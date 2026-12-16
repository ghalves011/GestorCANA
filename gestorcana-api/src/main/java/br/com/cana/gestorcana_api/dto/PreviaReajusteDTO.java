package br.com.cana.gestorcana_api.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * O que um reajuste da mensalidade grava (prévia e resultado do reajuste).
 *
 * mesFim                : último mês alterado. É 12, ou o mês anterior à próxima vigência do mesmo ano.
 * vigenciaExistente     : já havia vigência em (ano, mesInicio); o reajuste troca o valor dela.
 * mesesAlterados        : meses PENDENTE cuja mensalidade muda (inclui os quitados por desconto).
 * jogadores             : jogadores distintos desses meses (inclui inativos).
 * valoresAnteriores     : de quais valores esses meses saem, com a quantidade de cada um.
 * quitadosPorDesconto   : meses cujo desconto fica igual ou maior que o novo valor. O desconto é
 *                         limitado ao novo valor e o mês quita como PAGO com R$ 0,00 (RN21).
 * pendentesAnosSeguintes: meses PENDENTE de anos posteriores já gerados, que NÃO são alterados.
 * resumo                : frase pronta para mostrar na tela.
 */
public record PreviaReajusteDTO(
        int ano,
        int mesInicio,
        int mesFim,
        BigDecimal valorNovo,
        boolean vigenciaExistente,
        int mesesAlterados,
        int jogadores,
        List<ValorAnterior> valoresAnteriores,
        List<QuitadoPorDesconto> quitadosPorDesconto,
        long pendentesAnosSeguintes,
        String resumo
) {
    public record ValorAnterior(BigDecimal valor, int meses) {
    }

    /** referencia: "Julho/2026". descontoNovo: o desconto depois do limite (= valor novo). */
    public record QuitadoPorDesconto(
            int jogadorId,
            String jogador,
            int mes,
            String referencia,
            BigDecimal mensalidadeAtual,
            BigDecimal desconto,
            BigDecimal descontoNovo
    ) {
    }
}
