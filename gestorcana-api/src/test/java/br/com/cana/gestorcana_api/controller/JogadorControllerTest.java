package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.service.JogadorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testa só a camada web: o JogadorService é simulado, então não há banco.
 * (Antes era @SpringBootTest, que subia o contexto inteiro e conectava no banco à toa.)
 */
@WebMvcTest(JogadorController.class)
class JogadorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JogadorService jogadorService;

    @Test
    @DisplayName("1. Deve listar todos os jogadores (HTTP 200 OK)")
    void deveListarTodosJogadores() throws Exception {
        mockMvc.perform(get("/jogadores")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("2. Deve listar apenas jogadores ativos com ?status=Ativo sem ambiguidade de rota")
    void deveListarJogadoresAtivos() throws Exception {
        Jogador ativo = new Jogador();
        ativo.setId(2);
        ativo.setNome("Ativo");
        Mockito.when(jogadorService.filtrarPorStatus("Ativo", false)).thenReturn(List.of(ativo));

        mockMvc.perform(get("/jogadores")
                .param("status", "Ativo")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nome", is("Ativo")));
    }

    @Test
    @DisplayName("3. Deverá buscar jogador por ID existente (HTTP 200)")
    void deveBuscarJogadorPorId() throws Exception {
        Jogador jogadorMock = new Jogador();
        jogadorMock.setId(1);
        jogadorMock.setNome("Jogador Teste");

        // A rota GET /jogadores/{id} usa buscarPorId (o teste antigo simulava listarTodos e recebia 404)
        Mockito.when(jogadorService.buscarPorId(1)).thenReturn(Optional.of(jogadorMock));

        mockMvc.perform(get("/jogadores/1")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(1)))
                .andExpect(jsonPath("$.nome", is("Jogador Teste")));
    }

    @Test
    @DisplayName("4. Deverá responder 404 para jogador inexistente")
    void deveResponder404ParaJogadorInexistente() throws Exception {
        Mockito.when(jogadorService.buscarPorId(99)).thenReturn(Optional.empty());

        mockMvc.perform(get("/jogadores/99")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }
}
