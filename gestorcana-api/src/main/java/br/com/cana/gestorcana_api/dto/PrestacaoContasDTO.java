package br.com.cana.gestorcana_api.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Prestação de contas de um mês já finalizado (RF31, RN22, RN23).
 *
 * "texto" é a mensagem pronta para o WhatsApp, montada só aqui na API para o desktop
 * e o mobile mostrarem exatamente o mesmo. As contagens e as despesas vêm junto para
 * conferência; o saldo e o total arrecadado ficam de fora de propósito.
 */
public record PrestacaoContasDTO(
        int ano,
        int mes,
        String referencia,
        long adimplentes,
        long inadimplentes,
        long dm,
        List<ItemDespesaPrestacaoDTO> despesas,
        BigDecimal totalDespesas,
        String texto
) {

    /** Uma despesa do mês, como aparece no texto (sem a data). */
    public record ItemDespesaPrestacaoDTO(
            String nome,
            int quantidade,
            BigDecimal total
    ) {
    }
}
