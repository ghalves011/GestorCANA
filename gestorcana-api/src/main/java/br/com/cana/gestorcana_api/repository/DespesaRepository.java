package br.com.cana.gestorcana_api.repository;

import br.com.cana.gestorcana_api.entity.Despesa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface DespesaRepository extends JpaRepository<Despesa, Integer> {

    // Período fechado [inicio, fim], da mais recente para a mais antiga (usa o índice em data)
    List<Despesa> findByDataBetweenOrderByDataDescIdDesc(LocalDate inicio, LocalDate fim);
}
