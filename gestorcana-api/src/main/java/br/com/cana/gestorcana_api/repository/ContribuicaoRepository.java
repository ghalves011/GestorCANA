package br.com.cana.gestorcana_api.repository;

import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ContribuicaoRepository extends JpaRepository<Contribuicao, Integer> {

    Optional<Contribuicao> findByJogadorIdAndMesAndAno(Integer jogadorId, Integer mes, Integer ano);

    List<Contribuicao> findByAno(Integer ano);

    List<Contribuicao> findByJogadorIdAndAno(Integer jogadorId, Integer ano);

    /**
     * Reajuste da mensalidade: os meses PENDENTE do ano entre mesDe e mesAte, de todos os
     * jogadores (inclusive inativos), por jogador e mês. PAGO e D.M ficam de fora.
     */
    @Query("SELECT c FROM Contribuicao c WHERE c.ano = :ano AND c.mes BETWEEN :mesDe AND :mesAte "
            + "AND c.situacao = br.com.cana.gestorcana_api.entity.SituacaoContribuicao.PENDENTE "
            + "ORDER BY c.jogadorId, c.mes")
    List<Contribuicao> listarPendentesDoPeriodo(@Param("ano") Integer ano, @Param("mesDe") Integer mesDe,
                                                @Param("mesAte") Integer mesAte);

    /** Quantos meses de anos depois de "ano" já existem nesta situação (aviso da prévia do reajuste). */
    long countByAnoGreaterThanAndSituacao(Integer ano, SituacaoContribuicao situacao);

    /** Tem algum mês já resolvido (PAGO ou D.M)? Usado para decidir entre exclusão física e lógica do jogador. */
    boolean existsByJogadorIdAndSituacaoNot(Integer jogadorId, SituacaoContribuicao situacao);

    /**
     * Pendências já vencidas (meses até ultimoMesVencido) de jogadores ativos.
     * Só é dívida o mês PENDENTE com valor devido (mensalidade - desconto) maior que zero (RN20/RN21)
     * e a partir do início da cobrança do jogador (RegraCobranca; inicioCobranca = inicioCobrancaEmMeses()).
     * Os isentos (goleiros e avulsos) vêm de RegraJogador.idsIsentosMensalidade, a mesma regra do podeJogar.
     * "ativo" nulo conta como ativo, igual ao resto do sistema.
     */
    default long contarPendentesVencidas(Integer ano, Integer ultimoMesVencido, Collection<Integer> idsIsentos,
                                         int inicioCobranca) {
        // NOT IN com lista vazia não é SQL válido: -1 nunca é id de jogador.
        List<Integer> ids = new ArrayList<>(idsIsentos == null ? List.of() : idsIsentos);
        ids.add(-1);
        return contarPendentesVencidasExceto(ano, ultimoMesVencido, ids, inicioCobranca);
    }

    @Query("SELECT COUNT(c) FROM Contribuicao c WHERE c.ano = :ano AND c.mes <= :ultimoMesVencido "
            + "AND c.situacao = br.com.cana.gestorcana_api.entity.SituacaoContribuicao.PENDENTE "
            + "AND (c.mensalidade - c.desconto) > 0 "
            + "AND c.jogadorId NOT IN :idsIsentos "
            + "AND c.jogadorId IN (SELECT j.id FROM Jogador j WHERE (j.ativo IS NULL OR j.ativo = true) "
            + "AND " + RegraCobranca.CONDICAO_SQL + ")")
    long contarPendentesVencidasExceto(@Param("ano") Integer ano, @Param("ultimoMesVencido") Integer ultimoMesVencido,
                                       @Param("idsIsentos") Collection<Integer> idsIsentos,
                                       @Param("inicioCobranca") int inicioCobranca);

    boolean existsByAno(Integer ano);

    @Transactional
    @Modifying
    @Query("DELETE FROM Contribuicao c WHERE c.jogadorId = :jogadorId "
            + "AND c.situacao = br.com.cana.gestorcana_api.entity.SituacaoContribuicao.PENDENTE")
    void deletarPendentesPorJogador(@Param("jogadorId") Integer jogadorId);

    // --- Caixa (RF20, RF21, RF31): somas e contagens feitas no banco (RNF02) ---
    //
    // Entrada = valor de toda contribuição PAGO ou DM (o DM vale R$ 0,00, então soma 0).
    // PENDENTE nunca entra: o "valor" dele é a mensalidade em aberto, não dinheiro recebido.
    // No resumo, a entrada conta no MÊS DE REFERÊNCIA da contribuição (colunas mes/ano),
    // não na data do pagamento: a mensalidade de janeiro registrada em junho é entrada de
    // janeiro, e a paga adiantada conta no mês a que se refere.
    // Os isentos não são excluídos das somas: o dinheiro que eles pagaram entrou no caixa.

    /** Soma de todas as entradas, desde o início (todas as temporadas). */
    @Query(value = "SELECT COALESCE(SUM(c.valor), 0) FROM public.contribuicao c "
            + "WHERE c.situacao <> 'PENDENTE'", nativeQuery = true)
    BigDecimal somarEntradas();

    /** Entradas dos anos de referência anteriores a "ano" (o saldo com que o ano começa). */
    @Query("SELECT COALESCE(SUM(c.valor), 0) FROM Contribuicao c "
            + "WHERE c.situacao <> br.com.cana.gestorcana_api.entity.SituacaoContribuicao.PENDENTE "
            + "AND c.ano < :ano")
    BigDecimal somarEntradasAntesDoAno(@Param("ano") int ano);

    /** Entradas de cada mês de referência do ano: linhas [mes, soma]. Meses sem entrada não aparecem. */
    @Query("SELECT c.mes, SUM(c.valor) FROM Contribuicao c "
            + "WHERE c.situacao <> br.com.cana.gestorcana_api.entity.SituacaoContribuicao.PENDENTE "
            + "AND c.ano = :ano "
            + "GROUP BY c.mes")
    List<Object[]> somarEntradasPorMes(@Param("ano") int ano);

    /**
     * Contagem por situação das contribuições de um mês de referência (prestação de contas, RN22),
     * só de jogadores ativos e sem os isentos (goleiros e avulsos, RN23).
     * Um mês anterior ao início da cobrança do jogador (RegraCobranca) não conta em nenhuma situação.
     * Mesmo critério de "ativo" das pendências do resumo da virada. Linhas [situacao, quantidade].
     */
    default List<Object[]> contarSituacoesDoMes(Integer ano, Integer mes, Collection<Integer> idsIsentos,
                                                int inicioCobranca) {
        // NOT IN com lista vazia não é SQL válido: -1 nunca é id de jogador.
        List<Integer> ids = new ArrayList<>(idsIsentos == null ? List.of() : idsIsentos);
        ids.add(-1);
        return contarSituacoesDoMesExceto(ano, mes, ids, inicioCobranca);
    }

    @Query("SELECT c.situacao, COUNT(c) FROM Contribuicao c WHERE c.ano = :ano AND c.mes = :mes "
            + "AND c.jogadorId NOT IN :idsIsentos "
            + "AND c.jogadorId IN (SELECT j.id FROM Jogador j WHERE (j.ativo IS NULL OR j.ativo = true) "
            + "AND " + RegraCobranca.CONDICAO_SQL + ") "
            + "GROUP BY c.situacao")
    List<Object[]> contarSituacoesDoMesExceto(@Param("ano") Integer ano, @Param("mes") Integer mes,
                                              @Param("idsIsentos") Collection<Integer> idsIsentos,
                                              @Param("inicioCobranca") int inicioCobranca);

    // --- Inadimplentes (relatório e, no futuro, a cobrança pelo WhatsApp, RF23) ---

    /**
     * Dívidas vencidas do ano, mês a mês, numa consulta só. Uma linha por mês em aberto:
     * [jogador_id, apelido, nome, telefone, mes, mensalidade, desconto, devido, total_jogador, total_geral].
     *
     * É dívida o mês PENDENTE com valor devido (mensalidade - desconto) maior que zero (RN20/RN21),
     * de janeiro até ateMes (o chamador garante que ateMes já venceu, RN18). D.M, pago e desconto
     * de 100% ficam de fora, assim como os meses anteriores ao início da cobrança (RegraCobranca).
     * O jogador aparece se tiver pelo menos um desses meses, e o total soma exatamente eles.
     * Mesmo critério de "ativo" das pendências da virada; os isentos (goleiros e avulsos) vêm de
     * RegraJogador.idsIsentosMensalidade.
     *
     * As somas (por jogador e geral) são feitas no banco (RNF02), com funções de janela.
     * Ordem: maior total devido primeiro; no empate, pelo apelido (ou o nome, se não houver); depois o mês.
     */
    default List<Object[]> listarDividasVencidas(int ano, int ateMes, Collection<Integer> idsIsentos,
                                                 int inicioCobranca) {
        // NOT IN com lista vazia não é SQL válido: -1 nunca é id de jogador.
        List<Integer> ids = new ArrayList<>(idsIsentos == null ? List.of() : idsIsentos);
        ids.add(-1);
        return listarDividasVencidasExceto(ano, ateMes, ids, inicioCobranca);
    }

    @Query(value = "SELECT j.id, j.apelido, j.nome, j.telefone, c.mes, c.mensalidade, c.desconto, "
            + "(c.mensalidade - c.desconto) AS devido, "
            + "SUM(c.mensalidade - c.desconto) OVER (PARTITION BY j.id) AS total_jogador, "
            + "SUM(c.mensalidade - c.desconto) OVER () AS total_geral "
            + "FROM public.contribuicao c "
            + "JOIN public.jogador j ON j.id = c.jogador_id "
            + "WHERE c.ano = :ano AND c.mes BETWEEN 1 AND :ateMes "
            + "AND c.situacao = 'PENDENTE' "
            + "AND (c.mensalidade - c.desconto) > 0 "
            + "AND (j.ativo IS NULL OR j.ativo = true) "
            + "AND " + RegraCobranca.CONDICAO_SQL + " "
            + "AND j.id NOT IN (:idsIsentos) "
            + "ORDER BY total_jogador DESC, LOWER(COALESCE(NULLIF(TRIM(j.apelido), ''), j.nome)), j.id, c.mes",
            nativeQuery = true)
    List<Object[]> listarDividasVencidasExceto(@Param("ano") int ano, @Param("ateMes") int ateMes,
                                               @Param("idsIsentos") Collection<Integer> idsIsentos,
                                               @Param("inicioCobranca") int inicioCobranca);
}
