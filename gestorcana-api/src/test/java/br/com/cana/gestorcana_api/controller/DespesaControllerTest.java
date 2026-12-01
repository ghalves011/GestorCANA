package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
import br.com.cana.gestorcana_api.service.DespesaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Controller + DespesaService de verdade; só o repository é simulado (sem banco).
 * Assim as regras do service (OUTROS, data futura) também são testadas pela resposta HTTP.
 */
@WebMvcTest(DespesaController.class)
@Import(DespesaService.class)
@TestPropertySource(properties = "gestorcana.api-key=chave-de-teste")
class DespesaControllerTest {

    // Valor falso, só para teste. Nunca use a chave real aqui.
    private static final String CHAVE = "chave-de-teste";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private DespesaRepository repository;

    private static LocalDate hojeSP() {
        return LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    }

    @BeforeEach
    void setUp() {
        when(repository.saveAndFlush(any(Despesa.class))).thenAnswer(inv -> {
            Despesa d = inv.getArgument(0);
            if (d.getId() == null) {
                d.setId(10);
            }
            return d;
        });
    }

    /** Despesa válida: 3 bolas a R$ 120,00. Cada teste troca só o campo que quer quebrar. */
    private Map<String, Object> valida() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nome", "Bolas");
        m.put("descricao", "Bolas oficiais");
        m.put("data", hojeSP().toString());
        m.put("tipo", "MATERIAL_ESPORTIVO");
        m.put("quantidade", 3);
        m.put("valorUnitario", new BigDecimal("120.00"));
        return m;
    }

    private Map<String, Object> com(String campo, Object valor) {
        Map<String, Object> m = valida();
        m.put(campo, valor);
        return m;
    }

    private ResultActions postar(Map<String, Object> corpo) throws Exception {
        return mockMvc.perform(post("/despesas")
                .header("X-API-KEY", CHAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(corpo)));
    }

    private void esperaErroNoCampo(Map<String, Object> corpo, String campo) throws Exception {
        postar(corpo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros." + campo, not(emptyOrNullString())));
        verify(repository, never()).saveAndFlush(any());
    }

    private Despesa despesa(int id) {
        Despesa d = new Despesa();
        d.setId(id);
        d.setNome("Bolas");
        d.setData(hojeSP());
        d.setTipo(TipoDespesa.MATERIAL_ESPORTIVO);
        d.setQuantidade(3);
        d.setValorUnitario(new BigDecimal("120.00"));
        return d;
    }

    // --- POST ---

    @Test
    @DisplayName("POST válido → 201 com o total calculado (3 x 120,00 = 360,00)")
    void criar() throws Exception {
        postar(valida())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", is(10)))
                .andExpect(jsonPath("$.nome", is("Bolas")))
                .andExpect(jsonPath("$.quantidade", is(3)))
                .andExpect(jsonPath("$.total", is(360.00)))
                .andExpect(jsonPath("$.tipoRotulo", is("Material esportivo")));
    }

    @Test
    @DisplayName("POST sem a chave → 401, nada gravado")
    void criarSemChave() throws Exception {
        mockMvc.perform(post("/despesas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valida())))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    // RN05: obrigatórios

    @Test
    @DisplayName("RN05: nome em branco → 400 no campo nome")
    void nomeEmBranco() throws Exception {
        esperaErroNoCampo(com("nome", "   "), "nome");
    }

    @Test
    @DisplayName("RN05: nome com mais de 100 caracteres → 400")
    void nomeLongo() throws Exception {
        esperaErroNoCampo(com("nome", "x".repeat(101)), "nome");
    }

    @Test
    @DisplayName("RN05: sem data → 400 no campo data")
    void semData() throws Exception {
        esperaErroNoCampo(com("data", null), "data");
    }

    @Test
    @DisplayName("RN05: sem tipo → 400 no campo tipo")
    void semTipo() throws Exception {
        esperaErroNoCampo(com("tipo", null), "tipo");
    }

    @Test
    @DisplayName("RN08: tipo fora do enum → 400 no campo tipo")
    void tipoInvalido() throws Exception {
        esperaErroNoCampo(com("tipo", "BOLAS"), "tipo");
    }

    @Test
    @DisplayName("RN05: sem quantidade → 400 no campo quantidade")
    void semQuantidade() throws Exception {
        esperaErroNoCampo(com("quantidade", null), "quantidade");
    }

    @Test
    @DisplayName("RN05: sem valor unitário → 400 no campo valorUnitario")
    void semValor() throws Exception {
        esperaErroNoCampo(com("valorUnitario", null), "valorUnitario");
    }

    @Test
    @DisplayName("RN05: descrição com mais de 500 caracteres → 400")
    void descricaoLonga() throws Exception {
        esperaErroNoCampo(com("descricao", "x".repeat(501)), "descricao");
    }

    @Test
    @DisplayName("RN05: OUTROS sem descrição → 400 no campo descricao")
    void outrosSemDescricao() throws Exception {
        Map<String, Object> corpo = com("tipo", "OUTROS");
        corpo.remove("descricao");
        esperaErroNoCampo(corpo, "descricao");
    }

    @Test
    @DisplayName("RN05: OUTROS com descrição → 201")
    void outrosComDescricao() throws Exception {
        postar(com("tipo", "OUTROS")).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("RN05: vários campos errados → uma mensagem para cada campo")
    void variosErros() throws Exception {
        Map<String, Object> corpo = valida();
        corpo.put("nome", "");
        corpo.put("quantidade", 0);
        corpo.put("valorUnitario", BigDecimal.ZERO);
        postar(corpo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.nome").exists())
                .andExpect(jsonPath("$.erros.quantidade").exists())
                .andExpect(jsonPath("$.erros.valorUnitario").exists());
    }

    // RN06: quantidade e valor

    @Test
    @DisplayName("RN06: quantidade 0 → 400")
    void quantidadeZero() throws Exception {
        esperaErroNoCampo(com("quantidade", 0), "quantidade");
    }

    @Test
    @DisplayName("RN06: quantidade negativa → 400")
    void quantidadeNegativa() throws Exception {
        esperaErroNoCampo(com("quantidade", -2), "quantidade");
    }

    @Test
    @DisplayName("RN06: quantidade 1.5 → 400 (não vira 1 em silêncio)")
    void quantidadeDecimal() throws Exception {
        esperaErroNoCampo(com("quantidade", 1.5), "quantidade");
    }

    @Test
    @DisplayName("RN06: quantidade 1 → 201 (mínimo aceito)")
    void quantidadeUm() throws Exception {
        postar(com("quantidade", 1)).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("RN06: valor unitário R$ 0,00 → 400")
    void valorZero() throws Exception {
        esperaErroNoCampo(com("valorUnitario", new BigDecimal("0.00")), "valorUnitario");
    }

    @Test
    @DisplayName("RN06: valor unitário negativo → 400")
    void valorNegativo() throws Exception {
        esperaErroNoCampo(com("valorUnitario", new BigDecimal("-5.00")), "valorUnitario");
    }

    @Test
    @DisplayName("RN06: valor unitário com 3 casas decimais → 400")
    void valorTresCasas() throws Exception {
        esperaErroNoCampo(com("valorUnitario", new BigDecimal("120.555")), "valorUnitario");
    }

    @Test
    @DisplayName("RN06: valor unitário R$ 0,01 → 201 (menor valor aceito)")
    void valorUmCentavo() throws Exception {
        postar(com("valorUnitario", new BigDecimal("0.01")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total", is(0.03)));
    }

    // RN07: data não futura (São Paulo)

    @Test
    @DisplayName("RN07: data de amanhã no fuso de São Paulo → 400 no campo data")
    void dataAmanha() throws Exception {
        esperaErroNoCampo(com("data", hojeSP().plusDays(1).toString()), "data");
    }

    @Test
    @DisplayName("RN07: data mal formatada → 400 no campo data")
    void dataMalFormatada() throws Exception {
        esperaErroNoCampo(com("data", "31/12/2026"), "data");
    }

    // --- PUT ---

    @Test
    @DisplayName("PUT válido → 200 com os dados novos")
    void alterar() throws Exception {
        when(repository.findById(5)).thenReturn(Optional.of(despesa(5)));
        mockMvc.perform(put("/despesas/5")
                        .header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(com("quantidade", 4))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(5)))
                .andExpect(jsonPath("$.total", is(480.00)));
    }

    @Test
    @DisplayName("PUT de despesa inexistente → 404")
    void alterarInexistente() throws Exception {
        when(repository.findById(99)).thenReturn(Optional.empty());
        mockMvc.perform(put("/despesas/99")
                        .header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valida())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem", is("Despesa não encontrada.")));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("PUT inválido → 400")
    void alterarInvalido() throws Exception {
        when(repository.findById(5)).thenReturn(Optional.of(despesa(5)));
        mockMvc.perform(put("/despesas/5")
                        .header("X-API-KEY", CHAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(com("quantidade", 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.quantidade").exists());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("PUT sem a chave → 401, nada lido nem gravado")
    void alterarSemChave() throws Exception {
        mockMvc.perform(put("/despesas/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valida())))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    // --- DELETE ---

    @Test
    @DisplayName("DELETE de despesa existente → 204")
    void excluir() throws Exception {
        when(repository.existsById(5)).thenReturn(true);
        mockMvc.perform(delete("/despesas/5").header("X-API-KEY", CHAVE))
                .andExpect(status().isNoContent());
        verify(repository).deleteById(5);
    }

    @Test
    @DisplayName("DELETE de despesa inexistente → 404")
    void excluirInexistente() throws Exception {
        when(repository.existsById(99)).thenReturn(false);
        mockMvc.perform(delete("/despesas/99").header("X-API-KEY", CHAVE))
                .andExpect(status().isNotFound());
        verify(repository, never()).deleteById(any());
    }

    @Test
    @DisplayName("DELETE sem a chave → 401")
    void excluirSemChave() throws Exception {
        mockMvc.perform(delete("/despesas/5")).andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    // --- GET (abertos, sem chave) ---

    @Test
    @DisplayName("GET /despesas sem chave → 200, cada item com o total")
    void listar() throws Exception {
        when(repository.findByDataBetweenOrderByDataDescIdDesc(any(), any())).thenReturn(List.of(despesa(1)));
        mockMvc.perform(get("/despesas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].total", is(360.00)));
    }

    @Test
    @DisplayName("GET /despesas com período → repassa as datas")
    void listarPeriodo() throws Exception {
        when(repository.findByDataBetweenOrderByDataDescIdDesc(any(), any())).thenReturn(List.of());
        mockMvc.perform(get("/despesas").param("inicio", "2026-03-01").param("fim", "2026-03-31"))
                .andExpect(status().isOk());
        verify(repository).findByDataBetweenOrderByDataDescIdDesc(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));
    }

    @Test
    @DisplayName("GET /despesas com data inválida → 400 no parâmetro")
    void listarDataInvalida() throws Exception {
        mockMvc.perform(get("/despesas").param("inicio", "01/03/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.inicio").exists());
    }

    @Test
    @DisplayName("GET /despesas/{id} → 200 ou 404")
    void buscarPorId() throws Exception {
        when(repository.findById(1)).thenReturn(Optional.of(despesa(1)));
        when(repository.findById(2)).thenReturn(Optional.empty());
        mockMvc.perform(get("/despesas/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total", is(360.00)));
        mockMvc.perform(get("/despesas/2")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /despesas/tipos → os 7 valores com rótulo")
    void tipos() throws Exception {
        mockMvc.perform(get("/despesas/tipos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[0].valor", is("MATERIAL_ESPORTIVO")))
                .andExpect(jsonPath("$[0].rotulo", is("Material esportivo")))
                .andExpect(jsonPath("$[6].valor", is("OUTROS")));
    }
}
