package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.config.ApiKeyFilter;
import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Rotas de /mensalidade de ponta a ponta (chave, status e corpo), no gestorcana_test. Rollback em cada teste. */
@SpringBootTest
@TestPropertySource(properties = "gestorcana.api-key=chave-de-teste")
@AutoConfigureMockMvc
@Transactional
class MensalidadeControllerTest {

    private static final String CHAVE = "chave-de-teste";
    private static final int ANO = 2099;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private ContribuicaoRepository contribuicaoRepository;
    @Autowired
    private JdbcTemplate jdbc;

    /** Jogador com agosto de ANO PENDENTE (R$ 50,00) e desconto de R$ 40,00. */
    private void jogadorComDescontoEmAgosto() {
        Jogador j = new Jogador();
        j.setNome("Teste Mensalidade Controller");
        j.setPosicao("Meia");
        j.setAtivo(true);
        j = jogadorRepository.saveAndFlush(j);
        Contribuicao c = new Contribuicao();
        c.setJogadorId(j.getId());
        c.setAno(ANO);
        c.setMes(8);
        c.setMensalidade(new BigDecimal("50.00"));
        c.setDesconto(new BigDecimal("40.00"));
        c.setValor(new BigDecimal("50.00"));
        c.setSituacao(SituacaoContribuicao.PENDENTE);
        contribuicaoRepository.saveAndFlush(c);
    }

    private static String corpo(int mesInicio, String valor, boolean confirmar) {
        return "{\"ano\": " + ANO + ", \"mesInicio\": " + mesInicio + ", \"valor\": " + valor
                + ", \"confirmarDescontos\": " + confirmar + "}";
    }

    @Test
    @DisplayName("GET /mensalidade/vigente é aberto e devolve só o valor e o início; sem valor cadastrado, 404")
    void vigenteAberta() throws Exception {
        mockMvc.perform(get("/mensalidade/vigente").param("ano", "2026").param("mes", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valor").value(50.0))
                .andExpect(jsonPath("$.anoInicio").value(2026))
                .andExpect(jsonPath("$.mesInicio").value(1))
                .andExpect(jsonPath("$.*", hasSize(3)));

        mockMvc.perform(get("/mensalidade/vigente").param("ano", "2025").param("mes", "12"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Não há valor de mensalidade cadastrado para Dezembro/2025."));
    }

    @Test
    @DisplayName("Sem chave: valores, prévia e reajuste → 401 e nada é gravado")
    void semChave401() throws Exception {
        int antes = jdbc.queryForObject("select count(*) from valor_mensalidade", Integer.class);

        mockMvc.perform(get("/mensalidade/valores"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(ApiKeyFilter.MENSAGEM_401));
        mockMvc.perform(get("/mensalidade/reajuste/previa").param("ano", "" + ANO)
                        .param("mesInicio", "7").param("valor", "60"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/mensalidade/reajuste").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(7, "60", true)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/mensalidade/reajuste").header(ApiKeyFilter.CABECALHO, "chave-errada")
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(7, "60", true)))
                .andExpect(status().isUnauthorized());

        org.junit.jupiter.api.Assertions.assertEquals(antes,
                jdbc.queryForObject("select count(*) from valor_mensalidade", Integer.class));
    }

    @Test
    @DisplayName("Com chave: lista as vigências e a prévia traz o resumo")
    void valoresEPrevia() throws Exception {
        mockMvc.perform(get("/mensalidade/valores").header(ApiKeyFilter.CABECALHO, CHAVE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ano").value(2026))
                .andExpect(jsonPath("$[0].mesInicio").value(1))
                .andExpect(jsonPath("$[0].referencia").value("Janeiro/2026"))
                .andExpect(jsonPath("$[0].valor").value(50.0));

        jogadorComDescontoEmAgosto();
        mockMvc.perform(get("/mensalidade/reajuste/previa").header(ApiKeyFilter.CABECALHO, CHAVE)
                        .param("ano", "" + ANO).param("mesInicio", "7").param("valor", "30,00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mesesAlterados").value(1))
                .andExpect(jsonPath("$.quitadosPorDesconto", hasSize(1)))
                .andExpect(jsonPath("$.quitadosPorDesconto[0].referencia").value("Agosto/2099"))
                .andExpect(jsonPath("$.resumo").value(startsWith(
                        "1 mês pendente de 1 jogador passará de R$ 50,00 para R$ 30,00 a partir de julho/2099.")));
    }

    @Test
    @DisplayName("Reajuste: valor <= 0 ou mês fora de 1 a 12 → 400 em texto")
    void reajuste400() throws Exception {
        for (String c : new String[] {corpo(7, "0", false), corpo(7, "-1", false), corpo(13, "60", false),
                corpo(0, "60", false), "{\"ano\": " + ANO + ", \"mesInicio\": 7}"}) {
            mockMvc.perform(post("/mensalidade/reajuste").header(ApiKeyFilter.CABECALHO, CHAVE)
                            .contentType(MediaType.APPLICATION_JSON).content(c))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN));
        }
        mockMvc.perform(get("/mensalidade/reajuste/previa").header(ApiKeyFilter.CABECALHO, CHAVE)
                        .param("ano", "" + ANO).param("mesInicio", "7").param("valor", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Reajuste: descontos que quitariam meses → 409 em JSON sem confirmar; 200 com confirmação")
    void reajuste409Descontos() throws Exception {
        jogadorComDescontoEmAgosto();

        mockMvc.perform(post("/mensalidade/reajuste").header(ApiKeyFilter.CABECALHO, CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(7, "30", false)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.mensagem").value(containsString("1 mês ficará quitado por desconto")))
                .andExpect(jsonPath("$.quitadosPorDesconto", hasSize(1)))
                .andExpect(jsonPath("$.quitadosPorDesconto[0].mes").value(8));

        mockMvc.perform(post("/mensalidade/reajuste").header(ApiKeyFilter.CABECALHO, CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(7, "30", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorNovo").value(30.0));
    }

    @Test
    @DisplayName("Reajuste em temporada encerrada → 409 em texto com a mensagem da RN02")
    void reajusteTemporadaEncerrada() throws Exception {
        jdbc.update("insert into temporada (id, ano, status) values (?, ?, 'ENCERRADA')", ANO, ANO);
        mockMvc.perform(post("/mensalidade/reajuste").header(ApiKeyFilter.CABECALHO, CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(7, "60", true)))
                .andExpect(status().isConflict())
                .andExpect(content().string("A temporada 2099 está encerrada e é somente leitura."));
    }
}
