package br.com.cana.gestorcana_api.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.ZoneId;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * /caixa/** com o contexto completo (filtro da chave + controller + banco de teste).
 */
@SpringBootTest
@TestPropertySource(properties = "gestorcana.api-key=chave-de-teste")
@AutoConfigureMockMvc
@Transactional
class CaixaControllerTest {

    // Valor falso, só para teste. Nunca use a chave real aqui.
    private static final String CHAVE = "chave-de-teste";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Sem a chave → 401 em todos os GET do caixa")
    void semChave401() throws Exception {
        mockMvc.perform(get("/caixa/saldo")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/caixa/resumo").param("ano", "2026")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/caixa/prestacao-contas").param("ano", "2026").param("mes", "1"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/caixa/saldo").header("X-API-KEY", "chave-errada")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Com a chave: saldo e resumo respondem 200 com os campos esperados")
    void comChave200() throws Exception {
        mockMvc.perform(get("/caixa/saldo").header("X-API-KEY", CHAVE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldo").isNumber())
                .andExpect(jsonPath("$.totalEntradas").isNumber())
                .andExpect(jsonPath("$.totalSaidas").isNumber())
                .andExpect(jsonPath("$.negativo").isBoolean());

        mockMvc.perform(get("/caixa/resumo").param("ano", "2026").header("X-API-KEY", CHAVE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ano").value(2026))
                .andExpect(jsonPath("$.meses", hasSize(12)))
                .andExpect(jsonPath("$.meses[0].nomeMes").value("Janeiro"))
                .andExpect(jsonPath("$.saldoFinal").isNumber());
    }

    @Test
    @DisplayName("Prestação de contas: mês passado → 200 com o texto; mês atual → 400 com mensagem")
    void prestacaoContas() throws Exception {
        YearMonth atual = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
        YearMonth anterior = atual.minusMonths(1);

        mockMvc.perform(get("/caixa/prestacao-contas").header("X-API-KEY", CHAVE)
                        .param("ano", String.valueOf(anterior.getYear()))
                        .param("mes", String.valueOf(anterior.getMonthValue())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.texto", startsWith("*Prestação de Contas – ")))
                .andExpect(jsonPath("$.texto", endsWith("Atenciosamente,\n*Diretoria*")))
                .andExpect(jsonPath("$.adimplentes").isNumber());

        mockMvc.perform(get("/caixa/prestacao-contas").header("X-API-KEY", CHAVE)
                        .param("ano", String.valueOf(atual.getYear()))
                        .param("mes", String.valueOf(atual.getMonthValue())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.mes", containsString("meses já finalizados")));
    }

    @Test
    @DisplayName("Parâmetro ausente ou inválido → 400 no formato { erros: { campo: mensagem } }")
    void parametrosInvalidos() throws Exception {
        mockMvc.perform(get("/caixa/resumo").header("X-API-KEY", CHAVE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.ano").exists());
        mockMvc.perform(get("/caixa/resumo").param("ano", "abc").header("X-API-KEY", CHAVE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.ano").exists());
        mockMvc.perform(get("/caixa/prestacao-contas").param("ano", "2020").param("mes", "13").header("X-API-KEY", CHAVE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.mes").exists());
    }
}
