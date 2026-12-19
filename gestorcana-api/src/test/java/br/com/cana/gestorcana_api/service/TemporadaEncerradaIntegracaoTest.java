package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.entity.*;
import br.com.cana.gestorcana_api.repository.*;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * RF03, RF04, RN02 e RN12 de ponta a ponta no gestorcana_test: requisição HTTP, regra e banco.
 * Cenário: 2026 vigente, com uma partida de Ana (2 amarelos e 1 gol); cada teste vira a
 * temporada quando precisa. Tudo é desfeito no final (@Transactional).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "gestorcana.api-key=chave-de-teste")
@ExtendWith(OutputCaptureExtension.class)
class TemporadaEncerradaIntegracaoTest {

    private static final String MENSAGEM = "A temporada 2026 está encerrada e é somente leitura.";
    private static final String SEM_VIGENTE = "Não existe temporada vigente.";
    private static final String NOME = "ANA TESTE ENCERRADA";
    private static final String LINHA_ANA = "$[?(@[0]=='" + NOME + "')]";
    private static final List<Object> GRID_AMARELO = List.of(List.of(NOME, "MEI", "🟨"));
    private static final List<Object> GRID_VAZIO = List.of();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TemporadaRepository temporadaRepository;
    @Autowired
    private PartidaRepository partidaRepository;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private RegraCobranca regraCobranca;
    @Autowired
    private JogadorPartidaRepository jogadorPartidaRepository;
    @Autowired
    private EventoRepository eventoRepository;
    @Autowired
    private ContribuicaoRepository contribuicaoRepository;

    private Jogador ana;
    private Partida partida2026;
    private JogadorPartida atuacao2026;

    @BeforeEach
    void setUp() {
        assertEquals(0, temporadaRepository.count(), "o gestorcana_test precisa estar sem temporadas");
        temporadaRepository.inserirVigenteComIdIgualAoAno(2026);

        ana = new Jogador();
        ana.setNome(NOME);
        ana.setApelido(NOME);
        ana.setPosicao("Meia");
        ana = jogadorRepository.saveAndFlush(ana);

        partida2026 = gravarPartida("Final 2026", 2026);
        atuacao2026 = gravarAtuacao(partida2026, 2, 1);
        recarregar();
    }

    // --- Apoio ---

    private Partida gravarPartida(String nome, int temporadaId) {
        Partida p = new Partida();
        p.setNomePartida(nome);
        p.setTemporadaId(temporadaId);
        p.setDataPartida(LocalDate.of(temporadaId, 6, 1));
        p.setGridAzul("[]");
        p.setGridVermelho("[]");
        p.setSumula("súmula original");
        return partidaRepository.saveAndFlush(p);
    }

    private JogadorPartida gravarAtuacao(Partida p, int amarelos, int gols) {
        JogadorPartida jp = new JogadorPartida();
        jp.setJogadorId(ana.getId());
        jp.setPartidaId(p.getId());
        jp.setTime("Azul");
        jp.setCartaoAmarelo(amarelos);
        jp.setGols(gols);
        return jogadorPartidaRepository.saveAndFlush(jp);
    }

    private void contribuicao(int ano, SituacaoContribuicao situacao) {
        Contribuicao c = new Contribuicao();
        c.setJogadorId(ana.getId());
        c.setAno(ano);
        c.setMes(12);
        c.setMensalidade(new BigDecimal("50.00"));
        c.setValor(new BigDecimal("50.00"));
        c.setSituacao(situacao);
        contribuicaoRepository.saveAndFlush(c);
    }

    private void recarregar() {
        em.flush();
        em.clear();
    }

    private TemporadaService temporadaService(String agora) {
        return new TemporadaService(temporadaRepository, partidaRepository, jogadorRepository, contribuicaoRepository,
                regraCobranca, Clock.fixed(Instant.parse(agora), ZoneId.of("America/Sao_Paulo")));
    }

    /** A virada de verdade, com o relógio fixo em 20/12/2026. */
    private void virar() {
        temporadaService("2026-12-20T12:00:00Z").virarTemporada();
        recarregar();
    }

    private void encerrar2026() {
        Temporada t = temporadaRepository.findById(2026).orElseThrow();
        t.setStatus(StatusTemporada.ENCERRADA);
        temporadaRepository.saveAndFlush(t);
    }

    /** Tudo que é esportivo, direto do banco: serve para provar que nada foi gravado. */
    private Map<String, List<Map<String, Object>>> retrato() {
        em.flush(); // se algo tivesse mudado só em memória, iria para o banco aqui
        return Map.of(
                "partida", jdbc.queryForList("select * from partida order by id"),
                "jogadorpartida", jdbc.queryForList("select * from jogadorpartida order by id"),
                "evento", jdbc.queryForList("select * from evento order by id"),
                "jogador", jdbc.queryForList("select * from jogador order by id"));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder pedido, Object corpo) throws Exception {
        if (corpo != null) {
            pedido.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(corpo));
        }
        return mockMvc.perform(pedido.header("X-API-KEY", "chave-de-teste"));
    }

    private void recusadoSemGravar(MockHttpServletRequestBuilder pedido, Object corpo) throws Exception {
        Map<String, List<Map<String, Object>>> antes = retrato();
        enviar(pedido, corpo)
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string(MENSAGEM));
        assertEquals(antes, retrato());
        em.clear();
    }

    private static Map<String, Object> corpoPartida(Integer id, Integer temporadaId) {
        Map<String, Object> p = new HashMap<>();
        p.put("id", id);
        p.put("temporadaId", temporadaId);
        p.put("dataPartida", "2026-12-06");
        p.put("nomePartida", "Enviada pelo cliente");
        p.put("sumula", "súmula nova");
        return p;
    }

    private static Map<String, Object> comGrids(Map<String, Object> partida, List<Object> azul) {
        return Map.of("partida", partida, "gridAzul", azul, "gridVermelho", GRID_VAZIO);
    }

    private Map<String, Object> corpoAtuacao(int partidaId) {
        return Map.of("jogadorId", ana.getId(), "partidaId", partidaId, "time", "Azul", "gols", 5);
    }

    private Map<String, Object> corpoEvento(int partidaId, String tipo) {
        return Map.of("jogadorId", ana.getId(), "partidaId", partidaId, "tipo", tipo);
    }

    private Partida enviadaPeloCliente() {
        recarregar();
        return partidaRepository.findAll().stream()
                .filter(p -> "Enviada pelo cliente".equals(p.getNomePartida())).findFirst().orElseThrow();
    }

    private Jogador anaGravada() {
        recarregar();
        return jogadorRepository.findById(ana.getId()).orElseThrow();
    }

    private Contribuicao dezembro2026() {
        recarregar();
        return contribuicaoRepository.findByJogadorIdAndAno(ana.getId(), 2026).get(0);
    }

    // --- RN02: temporada encerrada é somente leitura ---

    @Test
    @DisplayName("Partida de 2026 encerrada: regravar, finalizar, editar e excluir → 409 e nada gravado")
    void partidaEncerrada() throws Exception {
        virar();
        int id = partida2026.getId();

        // Com id, vale a temporada GRAVADA: mentir no corpo (2027) não move nem altera a partida
        for (Integer temporadaDoCorpo : new Integer[] { 2026, 2027, null }) {
            Map<String, Object> p = corpoPartida(id, temporadaDoCorpo);
            recusadoSemGravar(post("/partidas"), p);
            recusadoSemGravar(post("/partidas/finalizar"), comGrids(p, GRID_AMARELO));
            recusadoSemGravar(put("/partidas/" + id), comGrids(p, GRID_AMARELO));
        }
        recusadoSemGravar(delete("/partidas/" + id), null);
    }

    @Test
    @DisplayName("Lance, cartão, presença e substituição em partida encerrada → 409 e nada gravado")
    void lancesEncerrados() throws Exception {
        virar();
        int jp = atuacao2026.getId();
        int p = partida2026.getId();

        recusadoSemGravar(post("/eventos"), corpoEvento(p, "GOL"));
        recusadoSemGravar(post("/eventos"), corpoEvento(p, "VERMELHO"));
        recusadoSemGravar(post("/jogador-partidas"), corpoAtuacao(p));
        recusadoSemGravar(put("/jogador-partidas/" + jp), corpoAtuacao(p));
        recusadoSemGravar(post("/jogador-partidas/" + jp + "/gol"), null);
        recusadoSemGravar(post("/jogador-partidas/" + jp + "/cartao-amarelo"), null);
        recusadoSemGravar(post("/jogador-partidas/substituicao?saiId=" + jp + "&entraId=" + jp), null);
        recusadoSemGravar(delete("/jogador-partidas/" + jp), null);
    }

    @Test
    @DisplayName("Presença e lance não saem de partida encerrada nem entram nela trocando a partida")
    void naoMoveEntreTemporadas() throws Exception {
        virar();
        Partida p2027 = gravarPartida("Abertura 2027", 2027);
        int jp2027 = gravarAtuacao(p2027, 0, 0).getId();
        Evento evento = new Evento();
        evento.setJogadorId(ana.getId());
        evento.setPartidaId(partida2026.getId());
        evento.setTipo("GOL");
        int evento2026 = eventoRepository.saveAndFlush(evento).getId();
        recarregar();

        recusadoSemGravar(put("/jogador-partidas/" + atuacao2026.getId()), corpoAtuacao(p2027.getId()));
        recusadoSemGravar(put("/jogador-partidas/" + jp2027), corpoAtuacao(partida2026.getId()));
        recusadoSemGravar(post("/jogador-partidas/substituicao?saiId=" + jp2027 + "&entraId=" + atuacao2026.getId()),
                null);
        recusadoSemGravar(post("/eventos"), Map.of("id", evento2026, "jogadorId", ana.getId(),
                "partidaId", p2027.getId(), "tipo", "GOL"));
    }

    @Test
    @DisplayName("Na vigente tudo continua funcionando: finalizar de novo, editar, gol, lance e excluir")
    void vigenteContinuaAberta() throws Exception {
        int id = partida2026.getId();
        Map<String, Object> p = corpoPartida(id, 2026);
        enviar(post("/partidas/finalizar"), comGrids(p, GRID_AMARELO))
                .andExpect(status().isOk()).andExpect(content().string("true"));
        recarregar();
        List<JogadorPartida> atuacoes = jogadorPartidaRepository.findByPartidaId(id);
        assertEquals(1, atuacoes.size());
        assertEquals(1, atuacoes.get(0).getCartaoAmarelo());

        enviar(post("/jogador-partidas/" + atuacoes.get(0).getId() + "/gol"), null).andExpect(status().isOk());
        enviar(put("/partidas/" + id), comGrids(p, GRID_VAZIO))
                .andExpect(status().isOk()).andExpect(content().string("true"));
        enviar(post("/eventos"), corpoEvento(id, "GOL")).andExpect(status().isCreated());
        enviar(delete("/partidas/" + id), null).andExpect(status().isOk());
        recarregar();
        assertTrue(partidaRepository.findById(id).isEmpty());
    }

    // --- RF04: partida nova vai para a vigente ---

    @Test
    @DisplayName("Partida nova vai para a vigente mesmo se o cliente mandar outra, com aviso no log")
    void partidaNovaNaVigente(CapturedOutput saida) throws Exception {
        virar();
        enviar(post("/partidas/finalizar"), comGrids(corpoPartida(null, 2026), GRID_VAZIO))
                .andExpect(status().isOk()).andExpect(content().string("true"));
        assertEquals(2027, enviadaPeloCliente().getTemporadaId());
        assertTrue(saida.getAll().contains("Temporada 2026 enviada pelo cliente foi ignorada"));

        partidaRepository.delete(enviadaPeloCliente());
        enviar(post("/partidas"), corpoPartida(null, null)).andExpect(status().isOk());
        assertEquals(2027, enviadaPeloCliente().getTemporadaId());
    }

    @Test
    @DisplayName("Partida da vigente regravada com outra temporada no corpo continua na vigente")
    void partidaGravadaNaoMuda() throws Exception {
        virar();
        Integer id = gravarPartida("Abertura 2027", 2027).getId();
        recarregar();
        enviar(post("/partidas"), corpoPartida(id, 2026)).andExpect(status().isOk());
        assertEquals(id, enviadaPeloCliente().getId());
        assertEquals(2027, enviadaPeloCliente().getTemporadaId());
    }

    @Test
    @DisplayName("Sem temporada vigente: criar partida → 409 e nada gravado; consulta sem filtro → 409")
    void semVigente() throws Exception {
        encerrar2026();
        long antes = partidaRepository.count();

        enviar(post("/partidas"), corpoPartida(null, 2026))
                .andExpect(status().isConflict()).andExpect(content().string(SEM_VIGENTE));
        enviar(post("/partidas/finalizar"), comGrids(corpoPartida(null, 2026), GRID_VAZIO))
                .andExpect(status().isConflict()).andExpect(content().string(SEM_VIGENTE));
        for (String rota : new String[] { "/partidas", "/estatisticas", "/contribuicoes", "/contribuicoes/detalhada" }) {
            enviar(get(rota), null).andExpect(status().isConflict()).andExpect(content().string(SEM_VIGENTE));
        }
        assertEquals(antes, partidaRepository.count());
    }

    // --- Janeiro, antes da virada ---

    @Test
    @DisplayName("05/01/2027 com 2026 vigente: partida nova e filtros padrão continuam em 2026")
    void janeiroAntesDaVirada() throws Exception {
        TemporadaService emJaneiro = temporadaService("2027-01-05T12:00:00Z");
        assertEquals(2026, emJaneiro.buscarVigente().orElseThrow().getAno());

        Map<String, Object> p = corpoPartida(null, 2027); // um app que usasse o relógio mandaria 2027
        p.put("dataPartida", "2027-01-05");
        enviar(post("/partidas"), p).andExpect(status().isOk());
        assertEquals(2026, enviadaPeloCliente().getTemporadaId());

        contribuicao(2026, SituacaoContribuicao.PENDENTE);
        enviar(get("/partidas"), null).andExpect(jsonPath("$", hasSize(2)));
        enviar(get("/estatisticas"), null).andExpect(jsonPath(LINHA_ANA + "[2]").value("2"));
        enviar(get("/contribuicoes/detalhada"), null)
                .andExpect(jsonPath("$[0].meses[11].situacao").value("PENDENTE"));
    }

    @Test
    @DisplayName("O padrão é a vigente, qualquer que seja o relógio do servidor")
    void padraoNaoDependeDoRelogio() throws Exception {
        // Vigente num ano distante do relógio: se algum ponto usasse o ano de hoje, falharia aqui
        encerrar2026();
        temporadaRepository.inserirVigenteComIdIgualAoAno(2061);
        recarregar();

        enviar(get("/partidas"), null).andExpect(jsonPath("$", hasSize(0)));
        enviar(post("/partidas"), corpoPartida(null, null)).andExpect(status().isOk());
        assertEquals(2061, enviadaPeloCliente().getTemporadaId());
        enviar(get("/partidas"), null).andExpect(jsonPath("$", hasSize(1)));
        enviar(get("/estatisticas"), null).andExpect(jsonPath(LINHA_ANA + "[2]").value("0"));
    }

    // --- RF03: consulta por temporada ---

    @Test
    @DisplayName("?temporada=2026 e ?temporada=2027 trazem só os dados de cada uma")
    void consultaPorTemporada() throws Exception {
        virar();
        gravarAtuacao(gravarPartida("Abertura 2027", 2027), 1, 3);
        contribuicao(2026, SituacaoContribuicao.PAGO);
        contribuicao(2027, SituacaoContribuicao.PENDENTE);
        recarregar();

        enviar(get("/temporadas"), null)
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(2027))
                .andExpect(jsonPath("$[0].ano").value(2027))
                .andExpect(jsonPath("$[0].status").value("VIGENTE"))
                .andExpect(jsonPath("$[1].id").value(2026))
                .andExpect(jsonPath("$[1].status").value("ENCERRADA"));

        enviar(get("/partidas?temporada=2026"), null)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nomePartida").value("Final 2026"));
        for (String rota : new String[] { "/partidas?temporada=2027", "/partidas" }) {
            enviar(get(rota), null)
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].nomePartida").value("Abertura 2027"));
        }

        enviar(get("/estatisticas?temporada=2026"), null)
                .andExpect(jsonPath(LINHA_ANA + "[1]").value("1"))
                .andExpect(jsonPath(LINHA_ANA + "[2]").value("2"));
        for (String rota : new String[] { "/estatisticas?temporada=2027", "/estatisticas" }) {
            enviar(get(rota), null)
                    .andExpect(jsonPath(LINHA_ANA + "[1]").value("3"))
                    .andExpect(jsonPath(LINHA_ANA + "[2]").value("1"));
        }

        for (String filtro : new String[] { "?temporada=2026", "?ano=2026" }) {
            enviar(get("/contribuicoes/detalhada" + filtro), null)
                    .andExpect(jsonPath("$[0].meses[11].situacao").value("PAGO"));
        }
        for (String filtro : new String[] { "?temporada=2027", "?ano=2027", "" }) {
            enviar(get("/contribuicoes/detalhada" + filtro), null)
                    .andExpect(jsonPath("$[0].meses[11].situacao").value("PENDENTE"));
        }
    }

    // --- Financeiro liberado ---

    @Test
    @DisplayName("Depois da virada: desconto, pagamento, estorno e D.M de dezembro/2026 funcionam")
    void financeiroLiberado() throws Exception {
        contribuicao(2026, SituacaoContribuicao.PENDENTE);
        virar();
        Map<String, Object> mes = Map.of("jogadorId", ana.getId(), "mes", 12, "ano", 2026);
        String query = "?jogadorId=" + ana.getId() + "&mes=12&ano=2026";

        enviar(put("/contribuicoes/desconto"),
                Map.of("jogadorId", ana.getId(), "mes", 12, "ano", 2026, "desconto", 20)).andExpect(status().isOk());
        assertEquals(0, new BigDecimal("20").compareTo(dezembro2026().getDesconto()));

        enviar(post("/contribuicoes"), mes).andExpect(status().isOk());
        assertEquals(SituacaoContribuicao.PAGO, dezembro2026().getSituacao());
        assertEquals(0, new BigDecimal("30").compareTo(dezembro2026().getValor()));

        enviar(delete("/contribuicoes" + query), null).andExpect(status().isOk());
        assertEquals(SituacaoContribuicao.PENDENTE, dezembro2026().getSituacao());

        enviar(delete("/contribuicoes/desconto" + query), null).andExpect(status().isOk());
        enviar(put("/contribuicoes/dm"), mes).andExpect(status().isOk());
        assertEquals(SituacaoContribuicao.DM, dezembro2026().getSituacao());
    }

    // --- RN12: cartões zerados na virada ---

    @Test
    @DisplayName("Virada: ninguém suspenso, iniciais zerados, 1º amarelo de 2027 não suspende e 2026 fica intacto")
    void cartoesRecomecam() throws Exception {
        Jogador j = anaGravada();
        j.setEstaSuspenso(true);
        j.setcAmarelosIniciais(2);
        j.setcVermelhosIniciais(1);
        jogadorRepository.saveAndFlush(j);

        virar();
        assertFalse(anaGravada().getEstaSuspenso());
        assertEquals(0, anaGravada().getcAmarelosIniciais());
        assertEquals(0, anaGravada().getcVermelhosIniciais());
        assertTrue(jogadorRepository.listarNomesSuspensosAtivos().isEmpty());

        enviar(post("/partidas/finalizar"), comGrids(corpoPartida(null, 2027), GRID_AMARELO))
                .andExpect(status().isOk()).andExpect(content().string("true"));
        assertFalse(anaGravada().getEstaSuspenso());
        assertEquals(1, jogadorPartidaRepository.buscarPorJogadorETemporada(ana.getId(), 2027).get(0)
                .getCartaoAmarelo());

        assertEquals(2, jogadorPartidaRepository.findById(atuacao2026.getId()).orElseThrow().getCartaoAmarelo());
        enviar(get("/estatisticas?temporada=2026"), null).andExpect(jsonPath(LINHA_ANA + "[2]").value("2"));
    }

    @Test
    @DisplayName("POST /eventos: conta só os amarelos da vigente e suspende no 3º")
    void eventosContamSoVigente() throws Exception {
        Map<String, Object> amarelo2026 = Map.of("jogadorId", ana.getId(), "partidaId", partida2026.getId(),
                "tipo", "AMARELO", "tipoEvento", "AMARELO");
        for (int i = 0; i < 2; i++) {
            enviar(post("/eventos"), amarelo2026).andExpect(status().isCreated());
        }
        assertFalse(anaGravada().getEstaSuspenso()); // tipo e tipoEvento iguais contam uma vez só
        virar();

        int p2027 = gravarPartida("Abertura 2027", 2027).getId();
        for (int i = 1; i <= 3; i++) {
            enviar(post("/eventos"), corpoEvento(p2027, "AMARELO")).andExpect(status().isCreated());
            assertEquals(i == 3, anaGravada().getEstaSuspenso(), "amarelo " + i + " de 2027");
        }
    }
}
