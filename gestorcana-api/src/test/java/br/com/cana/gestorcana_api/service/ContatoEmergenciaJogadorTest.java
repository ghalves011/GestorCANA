package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.entity.Endereco;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.StatusTemporada;
import br.com.cana.gestorcana_api.repository.TemporadaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * RF06: contato de emergência do jogador (coluna jogador.contatoemergencia), no gestorcana_test.
 *
 * Cadastro: null, "" ou só espaços gravam null; mais de 60 caracteres é recusado.
 * Edição: sem a chave (null) mantém o valor do banco, porque o APK 1.0.10 e o desktop
 * antigo não conhecem o campo; "" limpa; texto grava.
 *
 * Sem temporada vigente (simulada), para o cadastro não gerar lote de contribuições.
 */
@SpringBootTest
class ContatoEmergenciaJogadorTest {

    private static final String MARCA = "Teste Contato RF06";

    @Autowired
    private JogadorService jogadorService;
    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private TemporadaRepository temporadaRepository;

    private final List<Jogador> criados = new ArrayList<>();

    @BeforeEach
    void semTemporadaVigente() {
        when(temporadaRepository.findByStatus(StatusTemporada.VIGENTE)).thenReturn(Optional.empty());
    }

    @AfterEach
    void limpar() {
        for (Jogador j : criados) {
            if (j.getId() == null) {
                continue;
            }
            Integer idEndereco = jdbc.queryForObject(
                    "select id_endereco from jogador where id = ?", Integer.class, j.getId());
            jdbc.update("delete from jogador where id = ?", j.getId());
            if (idEndereco != null) {
                jdbc.update("delete from endereco where id = ?", idEndereco);
            }
        }
        jdbc.update("delete from jogador where nome like ?", MARCA.toUpperCase() + "%");
    }

    /** Jogador que passa em todas as validações do cadastro. */
    private Jogador novo(String sufixo, String contato) {
        Jogador j = new Jogador();
        j.setNome(MARCA + " " + sufixo);
        j.setApelido("RF06 " + sufixo);
        j.setPosicao("Meia");
        j.setDataAdmissao(LocalDate.of(2020, 1, 1));
        j.setDataNascimento(LocalDate.of(1990, 1, 1));
        j.setCpf(String.valueOf(ThreadLocalRandom.current().nextLong(10_000_000_000L, 99_999_999_999L)));
        j.setRg("12345678");
        j.setTelefone("11999998888");
        j.setTelefoneEmergencia("11988887777");
        j.setContatoEmergencia(contato);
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

    private Jogador cadastrar(String sufixo, String contato) {
        Jogador j = novo(sufixo, contato);
        criados.add(j);
        assertEquals("OK", jogadorService.salvarJogador(j));
        assertNotNull(j.getId());
        return j;
    }

    /** O que está gravado na coluna, lido direto do banco. */
    private String contatoNoBanco(Jogador j) {
        return jdbc.queryForObject("select contatoemergencia from jogador where id = ?", String.class, j.getId());
    }

    /** Simula o PUT: um objeto novo com o mesmo id, como chega do JSON. */
    private String editar(Jogador gravado, String contato) {
        Jogador edicao = novo("Editado", contato);
        edicao.setId(gravado.getId());
        edicao.setCpf(gravado.getCpf());
        edicao.getEndereco().setId(gravado.getEndereco().getId());
        return jogadorService.atualizarJogador(edicao);
    }

    @Test
    @DisplayName("Cadastro com contato de emergência grava o texto (sem os espaços das pontas)")
    void cadastroComContato() {
        Jogador j = cadastrar("Com", "  Maria (esposa) ");
        assertEquals("Maria (esposa)", contatoNoBanco(j));
    }

    @Test
    @DisplayName("Cadastro sem contato (null, \"\" ou só espaços) grava null")
    void cadastroSemContato() {
        assertNull(contatoNoBanco(cadastrar("Nulo", null)));
        assertNull(contatoNoBanco(cadastrar("Vazio", "")));
        assertNull(contatoNoBanco(cadastrar("Espacos", "   ")));
    }

    @Test
    @DisplayName("Contato com 60 caracteres passa; com 61 é recusado no cadastro e na edição")
    void recusaMaisDe60Caracteres() {
        Jogador j = cadastrar("Limite", "a".repeat(60));
        assertEquals("a".repeat(60), contatoNoBanco(j));

        Jogador longo = novo("Longo", "b".repeat(61));
        criados.add(longo);
        String erro = jogadorService.salvarJogador(longo);
        assertEquals("O contato de emergência deve ter no máximo 60 caracteres.", erro);
        assertNull(longo.getId());

        assertEquals("O contato de emergência deve ter no máximo 60 caracteres.", editar(j, "c".repeat(61)));
        assertEquals("a".repeat(60), contatoNoBanco(j));
    }

    @Test
    @DisplayName("Edição sem a chave (cliente antigo) mantém o contato que está no banco")
    void edicaoSemChaveMantem() {
        Jogador j = cadastrar("Mantem", "Mãe");
        assertEquals("OK", editar(j, null));
        assertEquals("Mãe", contatoNoBanco(j));
    }

    @Test
    @DisplayName("Edição com \"\" (ou só espaços) limpa o contato")
    void edicaoVaziaLimpa() {
        Jogador j = cadastrar("Limpa", "Esposa");
        assertEquals("OK", editar(j, ""));
        assertNull(contatoNoBanco(j));

        Jogador k = cadastrar("LimpaEspacos", "Esposa");
        assertEquals("OK", editar(k, "   "));
        assertNull(contatoNoBanco(k));
    }

    @Test
    @DisplayName("Edição com texto grava o novo contato")
    void edicaoComTextoGrava() {
        Jogador j = cadastrar("Troca", "Mãe");
        assertEquals("OK", editar(j, " João (irmão) "));
        assertEquals("João (irmão)", contatoNoBanco(j));
    }
}
