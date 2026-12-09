package br.com.cana.gestorcana_api.dto;

import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.util.MesCobravel;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Um mês da matriz detalhada de contribuições (GET /contribuicoes/detalhada).
 *
 * divida          : true só para PENDENTE com valor devido maior que zero (RN20/RN21), num mês
 *                   cobrável, ou seja, a partir da admissão do jogador (MesCobravel).
 * descontoIntegral: desconto de 100% ("Desc. 100%"), diferente do D.M.
 */
public record MesContribuicaoDTO(
        int mes,
        SituacaoContribuicao situacao,
        BigDecimal mensalidade,
        BigDecimal desconto,
        BigDecimal valorDevido,
        BigDecimal valor,
        LocalDate dataPagamento,
        boolean divida,
        boolean descontoIntegral
) {
    /** admissao: a data de admissão do jogador (null = cadastro antigo, todos os meses cobráveis). */
    public static MesContribuicaoDTO de(Contribuicao c, LocalDate admissao) {
        return new MesContribuicaoDTO(
                c.getMes(),
                c.getSituacaoEfetiva(),
                c.getMensalidade(),
                c.getDesconto(),
                c.getValorDevido(),
                c.getValor(),
                c.getDataPagamento(),
                c.isDivida() && MesCobravel.cobravel(c.getAno(), c.getMes(), admissao),
                c.isDescontoIntegral());
    }
}
