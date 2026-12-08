package br.com.cana.gestorcana_api.repository;

import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface DespesaRepository extends JpaRepository<Despesa, Integer> {

    // Período fechado [inicio, fim], da mais recente para a mais antiga (usa o índice em data)
    List<Despesa> findByDataBetweenOrderByDataDescIdDesc(LocalDate inicio, LocalDate fim);

    // Período fechado [inicio, fim], em ordem de data (prestação de contas, RN22)
    List<Despesa> findByDataBetweenOrderByDataAscIdAsc(LocalDate inicio, LocalDate fim);

    // --- Caixa (RF20, RF21): somas no banco (RNF02). Total = quantidade x valor unitário (RF16). ---

    /** Soma de todas as despesas, desde o início. */
    @Query("SELECT COALESCE(SUM(d.quantidade * d.valorUnitario), 0) FROM Despesa d")
    BigDecimal somarTotal();

    /** Soma das despesas com data no período fechado [inicio, fim]. */
    @Query("SELECT COALESCE(SUM(d.quantidade * d.valorUnitario), 0) FROM Despesa d "
            + "WHERE d.data BETWEEN :inicio AND :fim")
    BigDecimal somarTotalEntre(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);

    /** Soma das despesas com data anterior a "data" (o saldo com que o ano começa). */
    @Query("SELECT COALESCE(SUM(d.quantidade * d.valorUnitario), 0) FROM Despesa d WHERE d.data < :data")
    BigDecimal somarTotalAntesDe(@Param("data") LocalDate data);

    /** Saídas de cada mês do ano, pela data da despesa: linhas [mes, soma]. Meses sem despesa não aparecem. */
    @Query(value = "SELECT CAST(EXTRACT(MONTH FROM d.data) AS integer) AS mes, "
            + "SUM(d.quantidade * d.valor_unitario) AS total "
            + "FROM public.despesa d "
            + "WHERE d.data >= make_date(:ano, 1, 1) AND d.data < make_date(:ano + 1, 1, 1) "
            + "GROUP BY 1", nativeQuery = true)
    List<Object[]> somarTotalPorMes(@Param("ano") int ano);

    // --- Relatório de despesas (RF17-RF19): período fechado [inicio, fim] e tipos (um só ou todos) ---
    // Somas no banco (RNF02). O "todos os tipos" é a lista inteira do enum, para não depender de
    // parâmetro nulo no SQL.

    /** As despesas do relatório, em ordem de data (a mais antiga primeiro). */
    List<Despesa> findByDataBetweenAndTipoInOrderByDataAscIdAsc(LocalDate inicio, LocalDate fim,
                                                                 Collection<TipoDespesa> tipos);

    /** Total geral do relatório: a soma das mesmas despesas listadas acima. */
    @Query("SELECT COALESCE(SUM(d.quantidade * d.valorUnitario), 0) FROM Despesa d "
            + "WHERE d.data BETWEEN :inicio AND :fim AND d.tipo IN :tipos")
    BigDecimal somarTotalEntrePorTipos(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                                       @Param("tipos") Collection<TipoDespesa> tipos);

    /** Subtotal por tipo (RF18): linhas [tipo, quantidade de despesas, soma]. Tipos sem despesa não aparecem. */
    @Query("SELECT d.tipo, COUNT(d), SUM(d.quantidade * d.valorUnitario) FROM Despesa d "
            + "WHERE d.data BETWEEN :inicio AND :fim AND d.tipo IN :tipos "
            + "GROUP BY d.tipo")
    List<Object[]> somarPorTipoEntre(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                                     @Param("tipos") Collection<TipoDespesa> tipos);
}
