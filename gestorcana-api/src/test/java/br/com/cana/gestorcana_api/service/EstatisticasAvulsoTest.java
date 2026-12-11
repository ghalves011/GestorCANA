package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.JogadorPartida;
import br.com.cana.gestorcana_api.entity.Partida;
import br.com.cana.gestorcana_api.repository.JogadorPartidaRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.repository.PartidaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * RN23: o avulso fica oculto só na tabela de Estatísticas.
 * Os números dele continuam gravados e nada muda para os outros jogadores nem para as partidas.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EstatisticasAvulsoTest {

    private static final int TEMPORADA = 2026;

    @Mock
    private PartidaRepository partidaRepository;
    @Mock
    private JogadorRepository jogadorRepository;
    @Mock
    private JogadorPartidaRepository jogadorPartidaRepository;

    private PartidaService partidaService;

    private final Jogador ana = jogador(1, "Ana");
    private final Jogador bia = jogador(2, "Bia");
    private final Jogador visitante = jogador(3, "Carlos"); // vira "AVULSO 1" no meio do teste
    private final Jogador goleiro = jogador(4, "Dida");
    private final List<Partida> partidas = new ArrayList<>();
    private final List<JogadorPartida> gravadas = new ArrayList<>();

    private static Jogador jogador(int id, String nome) {
        Jogador j = new Jogador();
        j.setId(id);
        j.setNome(nome);
        j.setAtivo(true);
        return j;
    }

    @BeforeEach
    void setUp() {
        partidaService = new PartidaService(partidaRepository, jogadorRepository, null, jogadorPartidaRepository, null, null);

        // Partida 10: Azul 3 x 1 Vermelho; o visitante fez 2 dos 3 gols do Azul
        partidas.add(partida(10, 3, 1));
        partidas.add(partida(11, 0, 0));
        atuacao(1, 10, 1, 1, 0);
        atuacao(3, 10, 2, 0, 1);
        atuacao(2, 10, 1, 0, 0);
        atuacao(1, 11, 0, 0, 0);
        atuacao(3, 11, 0, 1, 0);
        atuacao(4, 10, 0, 0, 0);
        atuacao(4, 11, 0, 0, 0);
        goleiro.setPosicao("Goleiro");

        when(jogadorRepository.findAll()).thenReturn(Arrays.asList(ana, bia, visitante, goleiro));
        when(partidaRepository.findByTemporadaId(TEMPORADA)).thenAnswer(inv -> new ArrayList<>(partidas));
        when(jogadorPartidaRepository.findByJogadorId(anyInt())).thenAnswer(inv -> gravadas.stream()
                .filter(jp -> jp.getJogadorId().equals(inv.getArgument(0))).toList());
    }

    private static Partida partida(int id, int golsAzul, int golsVermelho) {
        Partida p = new Partida();
        p.setId(id);
        p.setTemporadaId(TEMPORADA);
        p.setGolsTimeAzul(golsAzul);
        p.setGolsTimeVermelho(golsVermelho);
        return p;
    }

    private void atuacao(int jogadorId, int partidaId, int gols, int amarelos, int vermelhos) {
        JogadorPartida jp = new JogadorPartida();
        jp.setJogadorId(jogadorId);
        jp.setPartidaId(partidaId);
        jp.setGols(gols);
        jp.setCartaoAmarelo(amarelos);
        jp.setCartaoVermelho(vermelhos);
        gravadas.add(jp);
    }

    private static Object[] linha(List<Object[]> tabela, String nome) {
        return tabela.stream().filter(l -> nome.equals(l[0])).findFirst().orElse(null);
    }

    @Test
    @DisplayName("Avulso: a linha some; as linhas dos outros, o placar e os totais das partidas não mudam")
    void avulsoSoSomeDaExibicao() {
        List<Object[]> antes = partidaService.carregarDadosTelaEstatisticas(TEMPORADA);
        assertNotNull(linha(antes, "Carlos"));
        int golsGravadosAntes = gravadas.stream().mapToInt(JogadorPartida::getGols).sum();

        visitante.setNome("AVULSO 1");
        visitante.setApelido("Avulso 1");
        List<Object[]> depois = partidaService.carregarDadosTelaEstatisticas(TEMPORADA);

        // Linha do avulso oculta (pelo nome e pelo apelido exibido)
        assertNull(linha(depois, "Avulso 1"));
        assertNull(linha(depois, "AVULSO 1"));
        assertEquals(antes.size() - 1, depois.size());

        // Nenhum número dos outros jogadores muda (gols, cartões e presença sobre o total de partidas)
        assertArrayEquals(linha(antes, "Ana"), linha(depois, "Ana"));
        assertArrayEquals(linha(antes, "Bia"), linha(depois, "Bia"));
        assertArrayEquals(new Object[] {"Ana", "1", "1", "0", "100%"}, linha(depois, "Ana"));
        assertArrayEquals(new Object[] {"Bia", "1", "0", "0", "50%"}, linha(depois, "Bia"));

        // O goleiro (isento de mensalidade, fora de Contribuições) continua nas Estatísticas
        assertArrayEquals(linha(antes, "Dida"), linha(depois, "Dida"));
        assertArrayEquals(new Object[] {"Dida", "0", "0", "0", "100%"}, linha(depois, "Dida"));

        // Placar e totais das partidas continuam contando o avulso
        assertEquals(3, partidas.get(0).getGolsTimeAzul());
        assertEquals(1, partidas.get(0).getGolsTimeVermelho());
        assertEquals(golsGravadosAntes, gravadas.stream().mapToInt(JogadorPartida::getGols).sum());
        int golsDaPartida10 = gravadas.stream().filter(jp -> jp.getPartidaId() == 10)
                .mapToInt(JogadorPartida::getGols).sum();
        assertEquals(partidas.get(0).getGolsTimeAzul() + partidas.get(0).getGolsTimeVermelho(), golsDaPartida10);

        // As atuações dele não foram apagadas nem alteradas
        assertEquals(2, gravadas.stream().filter(jp -> jp.getJogadorId() == 3).count());
        verify(jogadorPartidaRepository, never()).delete(any());
        verify(jogadorPartidaRepository, never()).deleteAll(any());
        verify(jogadorPartidaRepository, never()).save(any());
        verify(partidaRepository, never()).save(any());
    }
}
