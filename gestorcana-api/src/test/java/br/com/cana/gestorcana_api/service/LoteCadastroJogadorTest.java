package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Endereco;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.entity.StatusTemporada;
import br.com.cana.gestorcana_api.entity.Temporada;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.TemporadaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * RF30: lote automático no cadastro (e na edição de quem deixa de ser isento), no gestorcana_test.
 *
 * Sem @Transactional na classe: o cadastro precisa abrir a própria transação para o teste
 * de falha provar que nada fica pela metade. Por isso os dados criados são apagados no @AfterEach.
 * A temporada vigente é simulada como 2099 (ano sem dados reais).
 */
@SpringBootTest
class LoteCadastroJogadorTest {

    private static final int ANO = 2099;
    private static final String MARCA = "Teste Lote RF30";

    @Autowired
    private JogadorService jogadorService;
    @Autowired
    private ContribuicaoRepository contribuicaoRepository;
    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private TemporadaRepository temporadaRepository;
    @SpyBean
    private ContribuicaoService contribuicaoService;
    @Autowired
    private MensalidadeService mensalidadeService;

    private final List<Jogador> criados = new ArrayList<>();

    @BeforeEach
    void vigente2099() {
        Temporada t = new Temporada();
        t.setAno(ANO);
        when(temporadaRepository.findByStatus(StatusTemporada.VIGENTE)).thenReturn(Optional.of(t));
    }

    @AfterEach
    void limpar() {
        jogadorService.usarRelogio(Clock.system(ZoneId.of("America/Sao_Paulo")));
        jdbc.update("delete from contribuicao where jogador_id in (select id from jogador where nome like ?)",
                MARCA.toUpperCase() + "%");
        for (Jogador j : criados) {
            Integer idEndereco = j.getEndereco() != null ? j.getEndereco().getId() : null;
            jdbc.update("delete from jogador where nome like ? and id = ?", MARCA.toUpperCase() + "%", j.getId());
            if (idEndereco != null) {
                jdbc.update("delete from endereco where id = ?", idEndereco);
            }
        }
        // Garante que nada com a marca ficou para trás (ex.: um cadastro que não devia ter gravado)
        jdbc.update("delete from jogador where nome like ?", MARCA.toUpperCase() + "%");
        // Vigências criadas pelos testes de reajuste (ANO não tem dados reais)
        jdbc.update("delete from valor_mensalidade where ano = ?", ANO);
    }

    /** Jogador que passa em todas as validações do cadastro. */
    private Jogador novo(String sufixo, String posicao, LocalDate admissao) {
        Jogador j = new Jogador();
        j.setNome(MARCA + " " + sufixo);
        j.setApelido("RF30 " + sufixo);
        j.setPosicao(posicao);
        j.setDataAdmissao(admissao);
        j.setDataNascimento(LocalDate.of(1990, 1, 1));
        j.setCpf(String.valueOf(ThreadLocalRandom.current().nextLong(10_000_000_000L, 99_999_999_999L)));
        j.setRg("12345678");
        j.setTelefone("11999998888");
        Endereco e = new Endereco();
        e.setLogradouro("Rua Teste");
        e.setNumero("1");
        e.setBairro("Centro");
        e.setCidade("Cana");
        e.setEstado("SP");
        e.setCep("01000-000");
        j.setEndereco(e);
        return j;
    }

    private Jogador cadastrar(Jogador j) {
        criados.add(j);
        assertEquals("OK", jogadorService.salvarJogador(j));
        assertNotNull(j.getId());
        return j;
    }

    private List<Integer> mesesDoLote(Jogador j) {
        return contribuicaoRepository.findByJogadorIdAndAno(j.getId(), ANO).stream()
                .map(Contribuicao::getMes).sorted().toList();
    }

    private static List<Integer> meses(int de, int ate) {
        return IntStream.rangeClosed(de, ate).boxed().toList();
    }

    private int jogadoresComNome(String nome) {
        return jdbc.queryForObject("select count(*) from jogador where nome = ?", Integer.class, nome.toUpperCase());
    }

    @Test
    @DisplayName("Cadastro novo: lote da temporada vigente do mês de admissão a dezembro, PENDENTE de R$ 50,00")
    void cadastroGeraLoteDaAdmissao() {
        Jogador j = cadastrar(novo("Maio", "Meia", LocalDate.of(ANO, 5, 20)));

        assertEquals(meses(5, 12), mesesDoLote(j));
        for (Contribuicao c : contribuicaoRepository.findByJogadorIdAndAno(j.getId(), ANO)) {
            assertEquals(SituacaoContribuicao.PENDENTE, c.getSituacao());
            assertEquals(0, new BigDecimal("50.00").compareTo(c.getMensalidade()));
            assertEquals(0, new BigDecimal("50.00").compareTo(c.getValor()));
            assertEquals(0, BigDecimal.ZERO.compareTo(c.getDesconto()));
        }
    }

    @Test
    @DisplayName("Admissão em ano anterior ao da temporada: janeiro a dezembro")
    void admissaoAnoAnterior() {
        Jogador j = cadastrar(novo("Antigo", "Zagueiro", LocalDate.of(ANO - 1, 11, 3)));
        assertEquals(meses(1, 12), mesesDoLote(j));
    }

    @Test
    @DisplayName("Admissão em ano futuro: cadastra, mas não gera nada agora")
    void admissaoAnoFuturo() {
        Jogador j = cadastrar(novo("Futuro", "Atacante", LocalDate.of(ANO + 1, 1, 10)));
        assertEquals(List.of(), mesesDoLote(j));
    }

    @Test
    @DisplayName("Goleiro ou avulso novo: nenhum lote")
    void isentosSemLote() {
        Jogador goleiro = cadastrar(novo("Goleiro", "Goleiro", LocalDate.of(ANO, 2, 1)));
        Jogador avulso = cadastrar(novo("Avulso", "Meia", LocalDate.of(ANO, 2, 1)));
        assertEquals(List.of(), mesesDoLote(goleiro));
        assertEquals(List.of(), mesesDoLote(avulso));
    }

    @Test
    @DisplayName("Sem duplicar: cadastro salvo duas vezes, geração repetida e mês que já existia")
    void semDuplicar() {
        // O mesmo cadastro enviado duas vezes
        Jogador j = cadastrar(novo("Duplo", "Meia", LocalDate.of(ANO, 9, 1)));
        assertEquals("OK", jogadorService.salvarJogador(j));
        assertEquals(meses(9, 12), mesesDoLote(j));
        assertEquals(List.of(), contribuicaoService.gerarLoteDoJogador(j, ANO, 9), "nada a gerar de novo");
        assertEquals(meses(9, 12), mesesDoLote(j));

        // Com parte do lote já existente, só os meses que faltam são criados
        Jogador k = cadastrar(novo("Ja Tinha", "Meia", LocalDate.of(ANO, 6, 1)));
        assertEquals(meses(1, 5), contribuicaoService.gerarLoteDoJogador(k, ANO, 1));
        assertEquals(meses(1, 12), mesesDoLote(k), "um mês de cada, sem repetir junho a dezembro");
    }

    @Test
    @DisplayName("Falha na geração do lote: o cadastro não fica pela metade (nem jogador, nem endereço)")
    void falhaNaGeracaoDesfazCadastro() {
        doThrow(new IllegalStateException("falha simulada no lote"))
                .when(contribuicaoService).gerarLoteDoJogador(any(), anyInt(), anyInt());
        Jogador j = novo("Falha", "Meia", LocalDate.of(ANO, 3, 1));
        criados.add(j);
        int enderecosAntes = jdbc.queryForObject("select count(*) from endereco", Integer.class);

        String resultado = jogadorService.salvarJogador(j);

        assertTrue(resultado.startsWith("Erro ao persistir dados no banco"), resultado);
        assertTrue(resultado.contains("falha simulada no lote"), resultado);
        assertEquals(0, jogadoresComNome(j.getNome()));
        assertEquals(enderecosAntes, jdbc.queryForObject("select count(*) from endereco", Integer.class));
    }

    @Test
    @DisplayName("Edição: goleiro que vira jogador de linha recebe o lote do mês atual (ou da admissão, se for depois)")
    void edicaoDeixaDeSerIsento() {
        jogadorService.usarRelogio(Clock.fixed(LocalDate.of(ANO, 8, 15).atStartOfDay().toInstant(ZoneOffset.UTC),
                ZoneOffset.UTC));

        Jogador g = cadastrar(novo("Ex Goleiro", "Goleiro", LocalDate.of(ANO, 3, 1)));
        assertEquals(List.of(), mesesDoLote(g));
        g.setPosicao("Meia");
        assertEquals("OK", jogadorService.atualizarJogador(g));
        assertEquals(meses(8, 12), mesesDoLote(g), "a partir do mês atual (agosto)");

        Jogador h = cadastrar(novo("Ex Goleiro Futuro", "Goleiro", LocalDate.of(ANO, 10, 1)));
        h.setPosicao("Volante");
        assertEquals("OK", jogadorService.atualizarJogador(h));
        assertEquals(meses(10, 12), mesesDoLote(h), "a partir da admissão (outubro), que é depois de agosto");
    }

    @Test
    @DisplayName("Edição sem mudar a isenção não gera lote; sem temporada vigente, o cadastro não gera nada")
    void edicaoSemMudancaESemVigente() {
        Jogador j = cadastrar(novo("Edicao", "Meia", LocalDate.of(ANO, 6, 1)));
        jdbc.update("delete from contribuicao where jogador_id = ?", j.getId());
        j.setTelefone("11988887777");
        assertEquals("OK", jogadorService.atualizarJogador(j));
        assertEquals(List.of(), mesesDoLote(j));

        when(temporadaRepository.findByStatus(StatusTemporada.VIGENTE)).thenReturn(Optional.empty());
        Jogador k = cadastrar(novo("Sem Vigente", "Meia", LocalDate.of(ANO, 6, 1)));
        assertEquals(List.of(), mesesDoLote(k));
    }

    @Test
    @DisplayName("Admissão obrigatória: cadastro e edição sem data são recusados, sem gravar nada")
    void admissaoObrigatoria() {
        Jogador semData = novo("Sem Admissao", "Meia", null);
        criados.add(semData);
        assertEquals("A data de admissão é obrigatória.", jogadorService.salvarJogador(semData));
        assertNull(semData.getId());
        assertEquals(0, jogadoresComNome(semData.getNome()));

        Jogador j = cadastrar(novo("Edicao Sem Data", "Meia", LocalDate.of(ANO, 4, 1)));
        j.setDataAdmissao(null);
        assertEquals("A data de admissão é obrigatória.", jogadorService.atualizarJogador(j));
        LocalDate noBanco = jdbc.queryForObject("select dataadmissao from jogador where id = ?", LocalDate.class,
                j.getId());
        assertEquals(LocalDate.of(ANO, 4, 1), noBanco, "a data gravada não muda");
    }

    @Test
    @DisplayName("Mensalidade: o cadastro usa o valor vigente de cada mês, inclusive depois de um reajuste")
    void cadastroDepoisDoReajusteUsaValorVigente() {
        // Antes do reajuste: R$ 50,00 (carga inicial da V7, desde jan/2026)
        Jogador a = cadastrar(novo("Antes Reajuste", "Meia", LocalDate.of(ANO, 1, 5)));
        for (Contribuicao c : contribuicaoRepository.findByJogadorIdAndAno(a.getId(), ANO)) {
            assertEquals(0, new BigDecimal("50.00").compareTo(c.getMensalidade()));
        }

        // Reajuste para R$ 65,00 a partir de julho (2099 não tem temporada: só a vigência e os pendentes)
        mensalidadeService.reajustar(ANO, 7, new BigDecimal("65"), false);

        Jogador b = cadastrar(novo("Depois Reajuste", "Meia", LocalDate.of(ANO, 5, 1)));
        List<Contribuicao> lote = contribuicaoRepository.findByJogadorIdAndAno(b.getId(), ANO);
        assertEquals(8, lote.size());
        for (Contribuicao c : lote) {
            String esperado = c.getMes() >= 7 ? "65.00" : "50.00";
            assertEquals(0, new BigDecimal(esperado).compareTo(c.getMensalidade()), "mês " + c.getMes());
            assertEquals(0, new BigDecimal(esperado).compareTo(c.getValor()), "mês " + c.getMes());
        }
    }

    @Test
    @DisplayName("mesInicialDoLote: sem data ou ano anterior = 1, mesmo ano = mês, ano futuro = 13")
    void mesInicialDoLote() {
        assertEquals(1, ContribuicaoService.mesInicialDoLote(ANO, null));
        assertEquals(1, ContribuicaoService.mesInicialDoLote(ANO, LocalDate.of(ANO - 3, 7, 1)));
        assertEquals(7, ContribuicaoService.mesInicialDoLote(ANO, LocalDate.of(ANO, 7, 31)));
        assertEquals(13, ContribuicaoService.mesInicialDoLote(ANO, LocalDate.of(ANO + 1, 1, 1)));
    }
}
