package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.entity.Partida;
import br.com.cana.gestorcana_api.entity.StatusTemporada;
import br.com.cana.gestorcana_api.entity.Temporada;
import br.com.cana.gestorcana_api.exception.RegraNegocioException;
import br.com.cana.gestorcana_api.repository.PartidaRepository;
import br.com.cana.gestorcana_api.repository.TemporadaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** RN02 e RF04 na regra central. Vigente = 2027, encerrada = 2026. */
class RegraTemporadaTest {

    private final TemporadaRepository temporadas = mock(TemporadaRepository.class);
    private final PartidaRepository partidas = mock(PartidaRepository.class);
    private final RegraTemporada regra = new RegraTemporada(temporadas, partidas);

    @BeforeEach
    void setUp() {
        Temporada vigente = temporada(2027, StatusTemporada.VIGENTE);
        Temporada encerrada = temporada(2026, StatusTemporada.ENCERRADA);
        when(temporadas.findById(2027)).thenReturn(Optional.of(vigente));
        when(temporadas.findById(2026)).thenReturn(Optional.of(encerrada));
        when(temporadas.findByStatus(StatusTemporada.VIGENTE)).thenReturn(Optional.of(vigente));
    }

    private static Temporada temporada(int ano, StatusTemporada status) {
        Temporada t = new Temporada();
        t.setId(ano);
        t.setAno(ano);
        t.setStatus(status);
        return t;
    }

    private static String erro(Executable operacao) {
        return assertThrows(RegraNegocioException.class, operacao).getMessage();
    }

    @Test
    @DisplayName("Vigente passa; encerrada lança com a mensagem certa")
    void exigirAberta() {
        assertDoesNotThrow(() -> regra.exigirAberta(2027));
        assertEquals("A temporada 2026 está encerrada e é somente leitura.", erro(() -> regra.exigirAberta(2026)));
    }

    @Test
    @DisplayName("Temporada nula ou inexistente também é recusada")
    void temporadaInexistente() {
        assertEquals("Temporada não encontrada.", erro(() -> regra.exigirAberta(null)));
        assertEquals("Temporada não encontrada.", erro(() -> regra.exigirAberta(1999)));
    }

    @Test
    @DisplayName("exigirPartidaAberta usa a temporada da partida gravada")
    void exigirPartidaAberta() {
        Partida antiga = new Partida();
        antiga.setTemporadaId(2026);
        Partida nova = new Partida();
        nova.setTemporadaId(2027);
        when(partidas.findById(1)).thenReturn(Optional.of(antiga));
        when(partidas.findById(2)).thenReturn(Optional.of(nova));

        assertEquals("A temporada 2026 está encerrada e é somente leitura.", erro(() -> regra.exigirPartidaAberta(1)));
        assertDoesNotThrow(() -> regra.exigirPartidaAberta(2));
    }

    @Test
    @DisplayName("Filtro sem temporada usa a vigente; com temporada, a pedida; sem vigente, erro")
    void idOuVigente() {
        assertEquals(2027, regra.idOuVigente(null));
        assertEquals(2026, regra.idOuVigente(2026));

        when(temporadas.findByStatus(StatusTemporada.VIGENTE)).thenReturn(Optional.empty());
        assertEquals("Não existe temporada vigente.", erro(() -> regra.idOuVigente(null)));
        assertEquals("Não existe temporada vigente.", erro(regra::vigente));
    }
}
