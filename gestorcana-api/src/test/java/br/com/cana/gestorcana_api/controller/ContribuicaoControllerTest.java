package br.com.cana.gestorcana_api.controller;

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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest
@TestPropertySource(properties = "gestorcana.api-key=chave-de-teste")
@AutoConfigureMockMvc
@Transactional // 🛡️ Rollback automático
class ContribuicaoControllerTest {

    private static final String CHAVE = "chave-de-teste";
    private static final int ANO = 2099;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private ContribuicaoRepository contribuicaoRepository;

    /** Jogador com o mês 1 de ANO pendente (R$ 50,00), na situação pedida. */
    private int jogadorComMes(SituacaoContribuicao situacao) {
        Jogador j = new Jogador();
        j.setNome("Teste Controller");
        j.setPosicao("Meia");
        j = jogadorRepository.saveAndFlush(j);
        Contribuicao c = new Contribuicao();
        c.setJogadorId(j.getId());
        c.setAno(ANO);
        c.setMes(1);
        c.setMensalidade(new BigDecimal("50.00"));
        c.setValor(situacao == SituacaoContribuicao.DM ? BigDecimal.ZERO : new BigDecimal("50.00"));
        c.setSituacao(situacao);
        contribuicaoRepository.saveAndFlush(c);
        return j.getId();
    }

    private static String corpo(int jogadorId, String extra) {
        return "{\"jogadorId\": " + jogadorId + ", \"mes\": 1, \"ano\": " + ANO + extra + "}";
    }

    @Test
    @DisplayName("1. Deve obter a matriz de contribuições do ano sem erros")
    void deveObterMatrizContribuicoes() throws Exception {
        mockMvc.perform(get("/contribuicoes")
                .param("ano", "2026")
                .param("busca", "")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("2. Deve testar geração de lote anual de mensalidades")
    void deveGerarLoteAnual() throws Exception {
        String payload = """
            {
                "ano": 2026,
                "valor": 50.0
            }
            """;

        mockMvc.perform(post("/contribuicoes/gerar-lote")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("2b. gerar-lote de ano anterior ao início da cobrança: 409 com mensagem clara, nada gravado")
    void loteAntesDoInicioDaCobranca() throws Exception {
        long antes = contribuicaoRepository.count();
        mockMvc.perform(post("/contribuicoes/gerar-lote")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ano\": 2025}"))
                .andExpect(status().isConflict())
                .andExpect(content().string("A cobrança começa em Janeiro/2026: não há lote de mensalidades para 2025."));
        org.junit.jupiter.api.Assertions.assertEquals(antes, contribuicaoRepository.count());
    }

    @Test
    @DisplayName("3. Deve solicitar texto do recibo de pagamento")
    void deveObterTextoRecibo() throws Exception {
        mockMvc.perform(get("/contribuicoes/recibo")
                .param("jogadorId", "999999")
                .param("mes", "8")
                .param("ano", "2026"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("4. Deve testar exclusão de pagamento de mensalidade")
    void deveExcluirPagamento() throws Exception {
        mockMvc.perform(delete("/contribuicoes")
                .header("X-API-KEY", "chave-de-teste")
                .param("jogadorId", "999999")
                .param("mes", "8")
                .param("ano", "2026"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("5. Endpoints novos de D.M e desconto sem a chave → 401")
    void endpointsNovosSemChave() throws Exception {
        mockMvc.perform(put("/contribuicoes/dm").contentType(MediaType.APPLICATION_JSON).content(corpo(1, "")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/contribuicoes/dm").param("jogadorId", "1").param("mes", "1").param("ano", "2099"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/contribuicoes/desconto").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(1, ", \"desconto\": 10")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/contribuicoes/desconto").param("jogadorId", "1").param("mes", "1").param("ano", "2099"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("6. Marcar e remover D.M com a chave")
    void dmComChave() throws Exception {
        int id = jogadorComMes(SituacaoContribuicao.PENDENTE);
        mockMvc.perform(put("/contribuicoes/dm").header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(id, "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("DM"))
                .andExpect(jsonPath("$.divida").value(false));
        mockMvc.perform(delete("/contribuicoes/dm").header("X-API-KEY", CHAVE)
                        .param("jogadorId", String.valueOf(id)).param("mes", "1").param("ano", String.valueOf(ANO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("PENDENTE"));
    }

    @Test
    @DisplayName("7. Desconto: 200, 400 (fora da faixa), 409 (mês pago) e 404 (sem cobrança)")
    void descontoCodigos() throws Exception {
        int pendente = jogadorComMes(SituacaoContribuicao.PENDENTE);
        mockMvc.perform(put("/contribuicoes/desconto").header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(pendente, ", \"desconto\": 20")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorDevido").value(30.0));
        mockMvc.perform(put("/contribuicoes/desconto").header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(pendente, ", \"desconto\": 60")))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("maior que a mensalidade")));
        mockMvc.perform(put("/contribuicoes/desconto").header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(pendente, ", \"desconto\": -1")))
                .andExpect(status().isBadRequest());

        int pago = jogadorComMes(SituacaoContribuicao.PAGO);
        mockMvc.perform(put("/contribuicoes/desconto").header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(pago, ", \"desconto\": 10")))
                .andExpect(status().isConflict())
                .andExpect(content().string("Desconto só pode ser aplicado em mês pendente."));
        mockMvc.perform(put("/contribuicoes/dm").header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(pago, "")))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/contribuicoes/desconto").header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo(999999, ", \"desconto\": 10")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Gere o lote")));
    }

    @Test
    @DisplayName("8. Pagamento em mês D.M responde 409; matriz detalhada responde 200")
    void pagamentoEmDmEMatrizDetalhada() throws Exception {
        int dm = jogadorComMes(SituacaoContribuicao.DM);
        mockMvc.perform(post("/contribuicoes").contentType(MediaType.APPLICATION_JSON).content(corpo(dm, ", \"valor\": 50")))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/contribuicoes/detalhada").param("ano", String.valueOf(ANO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.jogadorId == " + dm + ")].meses[0].situacao").value("DM"));
    }

    @Test
    @DisplayName("9. RF29: pagamento sem lote responde 409 com a mensagem e não grava nada")
    void pagamentoSemLote() throws Exception {
        Jogador j = new Jogador();
        j.setNome("Teste Sem Lote");
        j.setPosicao("Meia");
        int id = jogadorRepository.saveAndFlush(j).getId();

        mockMvc.perform(post("/contribuicoes").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(id, ", \"valor\": 50")))
                .andExpect(status().isConflict())
                .andExpect(content().string(
                        "Lote não gerado para este jogador. Gere o lote antes de registrar o pagamento."));

        // Nada gravado: nem a linha do mês, nem outra qualquer do jogador
        org.junit.jupiter.api.Assertions.assertTrue(
                contribuicaoRepository.findByJogadorIdAndMesAndAno(id, 1, ANO).isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(contribuicaoRepository.findByJogadorIdAndAno(id, ANO).isEmpty());
    }

    @Test
    @DisplayName("10. RF29: pagamento com lote grava o valor devido, não o valor enviado")
    void pagamentoComLote() throws Exception {
        int id = jogadorComMes(SituacaoContribuicao.PENDENTE);

        mockMvc.perform(post("/contribuicoes").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(id, ", \"valor\": 999")))
                .andExpect(status().isOk())
                .andExpect(content().string("OK"));

        Contribuicao c = contribuicaoRepository.findByJogadorIdAndMesAndAno(id, 1, ANO).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(SituacaoContribuicao.PAGO, c.getSituacao());
        org.junit.jupiter.api.Assertions.assertEquals(0, new BigDecimal("50.00").compareTo(c.getValor()));
    }
}
