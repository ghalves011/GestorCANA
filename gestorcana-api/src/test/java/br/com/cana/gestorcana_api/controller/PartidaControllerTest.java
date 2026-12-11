package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.entity.StatusTemporada;
import br.com.cana.gestorcana_api.entity.Temporada;
import br.com.cana.gestorcana_api.repository.TemporadaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional // 🛡️ Rollback automático
class PartidaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TemporadaRepository temporadaRepository;

    @Test
    @DisplayName("1. Deve listar todas as partidas da temporada com sucesso")
    void deveListarPartidasPorTemporada() throws Exception {
        mockMvc.perform(get("/partidas")
                .param("temporada", "2026")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("2. Deve retornar 404 para ID inexistente")
    void deveBuscarPartidaPorIdInexistente() throws Exception {
        mockMvc.perform(get("/partidas/999999")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("3. Deve salvar nova partida enviando temporadaId correto")
    void deveSalvarNovaPartida() throws Exception {
        // O banco de teste nasce vazio: cria a temporada aqui (desfeita no rollback).
        // VIGENTE: partida nova só entra na temporada vigente (RF04).
        Temporada temporada = new Temporada();
        temporada.setAno(2099);
        temporada.setStatus(StatusTemporada.VIGENTE);
        int temporadaId = temporadaRepository.saveAndFlush(temporada).getId();

        // Usa a propriedade 'temporadaId' exata da Entity Partida.java
        String partidaJson = """
            {
                "temporadaId": %d,
                "dataPartida": "2026-08-08",
                "nomePartida": "Partida de Teste Automático",
                "golsTimeAzul": 2,
                "golsTimeVermelho": 1
            }
            """.formatted(temporadaId);

        mockMvc.perform(post("/partidas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(partidaJson))
                .andExpect(status().isOk());
    }
}