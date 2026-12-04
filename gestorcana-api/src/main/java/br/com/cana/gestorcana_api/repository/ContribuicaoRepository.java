package br.com.cana.gestorcana_api.repository;

import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ContribuicaoRepository extends JpaRepository<Contribuicao, Integer> {

    Optional<Contribuicao> findByJogadorIdAndMesAndAno(Integer jogadorId, Integer mes, Integer ano);

    List<Contribuicao> findByAno(Integer ano);

    /** Tem algum mês já resolvido (PAGO ou D.M)? Usado para decidir entre exclusão física e lógica do jogador. */
    boolean existsByJogadorIdAndSituacaoNot(Integer jogadorId, SituacaoContribuicao situacao);

    /**
     * Pendências já vencidas (meses até ultimoMesVencido) de jogadores ativos.
     * Só é dívida o mês PENDENTE com valor devido (mensalidade - desconto) maior que zero (RN20/RN21).
     * Os isentos (goleiros e avulsos) vêm de RegraJogador.idsIsentosMensalidade, a mesma regra do podeJogar.
     * "ativo" nulo conta como ativo, igual ao resto do sistema.
     */
    default long contarPendentesVencidas(Integer ano, Integer ultimoMesVencido, Collection<Integer> idsIsentos) {
        // NOT IN com lista vazia não é SQL válido: -1 nunca é id de jogador.
        List<Integer> ids = new ArrayList<>(idsIsentos == null ? List.of() : idsIsentos);
        ids.add(-1);
        return contarPendentesVencidasExceto(ano, ultimoMesVencido, ids);
    }

    @Query("SELECT COUNT(c) FROM Contribuicao c WHERE c.ano = :ano AND c.mes <= :ultimoMesVencido "
            + "AND c.situacao = br.com.cana.gestorcana_api.entity.SituacaoContribuicao.PENDENTE "
            + "AND (c.mensalidade - c.desconto) > 0 "
            + "AND c.jogadorId NOT IN :idsIsentos "
            + "AND c.jogadorId IN (SELECT j.id FROM Jogador j WHERE (j.ativo IS NULL OR j.ativo = true))")
    long contarPendentesVencidasExceto(@Param("ano") Integer ano, @Param("ultimoMesVencido") Integer ultimoMesVencido,
                                       @Param("idsIsentos") Collection<Integer> idsIsentos);

    boolean existsByAno(Integer ano);

    @Transactional
    @Modifying
    @Query("DELETE FROM Contribuicao c WHERE c.jogadorId = :jogadorId "
            + "AND c.situacao = br.com.cana.gestorcana_api.entity.SituacaoContribuicao.PENDENTE")
    void deletarPendentesPorJogador(@Param("jogadorId") Integer jogadorId);
}
