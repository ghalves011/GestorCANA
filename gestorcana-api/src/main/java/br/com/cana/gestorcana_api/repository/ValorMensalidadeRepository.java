package br.com.cana.gestorcana_api.repository;

import br.com.cana.gestorcana_api.entity.ValorMensalidade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ValorMensalidadeRepository extends JpaRepository<ValorMensalidade, Integer> {

    /**
     * A vigência mais recente com (ano, mes_inicio) <= (ano, mes), inclusive de anos anteriores.
     * Vazia se não houver nenhuma até ali. Use MensalidadeService.valorVigente, não esta consulta.
     */
    @Query(value = "SELECT * FROM public.valor_mensalidade "
            + "WHERE ano < :ano OR (ano = :ano AND mes_inicio <= :mes) "
            + "ORDER BY ano DESC, mes_inicio DESC LIMIT 1", nativeQuery = true)
    Optional<ValorMensalidade> buscarVigente(@Param("ano") int ano, @Param("mes") int mes);

    /**
     * A primeira vigência DEPOIS de (ano, mes) no mesmo ano: o reajuste para antes dela.
     */
    @Query(value = "SELECT * FROM public.valor_mensalidade "
            + "WHERE ano = :ano AND mes_inicio > :mes "
            + "ORDER BY mes_inicio LIMIT 1", nativeQuery = true)
    Optional<ValorMensalidade> buscarProximaNoAno(@Param("ano") int ano, @Param("mes") int mes);

    Optional<ValorMensalidade> findByAnoAndMesInicio(Integer ano, Integer mesInicio);

    List<ValorMensalidade> findAllByOrderByAnoAscMesInicioAsc();
}
