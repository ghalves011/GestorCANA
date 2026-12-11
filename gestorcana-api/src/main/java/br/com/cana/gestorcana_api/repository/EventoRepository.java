package br.com.cana.gestorcana_api.repository;

import br.com.cana.gestorcana_api.entity.Evento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EventoRepository extends JpaRepository<Evento, Integer> {

    List<Evento> findByPartidaId(Integer partidaId);

    List<Evento> findByJogadorId(Integer jogadorId);

    boolean existsByJogadorId(Integer jogadorId);

    // Amarelos do jogador só nas partidas de uma temporada (RN12). O tipo pode vir em
    // "tipo" ou em "tipoEvento"; o evento que tem os dois conta uma vez só.
    @Query("SELECT COUNT(e) FROM Evento e WHERE e.jogadorId = :jogadorId "
            + "AND (e.tipo = 'AMARELO' OR e.tipoEvento = 'AMARELO') "
            + "AND e.partidaId IN (SELECT p.id FROM Partida p WHERE p.temporadaId = :temporadaId)")
    long contarAmarelosNaTemporada(@Param("jogadorId") Integer jogadorId,
                                   @Param("temporadaId") Integer temporadaId);
}