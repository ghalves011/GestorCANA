package br.com.cana.gestorcana_api.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class ApiKeyFilterTest {

    // Valor falso, só para teste. Nunca use a chave real aqui.
    private static final String CHAVE_TESTE = "chave-de-teste";

    private final ApiKeyFilter filtro = new ApiKeyFilter(CHAVE_TESTE);

    /** Executa o filtro e devolve a resposta; a cadeia guarda a requisição se ela passou. */
    private MockHttpServletResponse executar(ApiKeyFilter f, MockHttpServletRequest req, MockFilterChain chain)
            throws Exception {
        MockHttpServletResponse resp = new MockHttpServletResponse();
        f.doFilter(req, resp, chain);
        return resp;
    }

    private void assertBarrado(MockHttpServletResponse resp, MockFilterChain chain) throws Exception {
        assertEquals(401, resp.getStatus());
        assertEquals(ApiKeyFilter.MENSAGEM_401, resp.getContentAsString());
        assertNull(chain.getRequest(), "a requisição não deveria chegar ao controller");
    }

    @Test
    @DisplayName("DELETE sem chave → 401")
    void deleteSemChave() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        assertBarrado(executar(filtro, new MockHttpServletRequest("DELETE", "/jogadores/1"), chain), chain);
    }

    @Test
    @DisplayName("DELETE com chave errada → 401")
    void deleteChaveErrada() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("DELETE", "/jogadores/1");
        req.addHeader(ApiKeyFilter.CABECALHO, "chave-errada");
        MockFilterChain chain = new MockFilterChain();
        assertBarrado(executar(filtro, req, chain), chain);
    }

    @Test
    @DisplayName("DELETE com a chave certa → passa")
    void deleteChaveCerta() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("DELETE", "/jogadores/1");
        req.addHeader(ApiKeyFilter.CABECALHO, CHAVE_TESTE);
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse resp = executar(filtro, req, chain);
        assertEquals(200, resp.getStatus());
        assertNotNull(chain.getRequest());
    }

    @Test
    @DisplayName("GET sem chave → passa")
    void getSemChave() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        executar(filtro, new MockHttpServletRequest("GET", "/temporadas/virada/resumo"), chain);
        assertNotNull(chain.getRequest());
    }

    @Test
    @DisplayName("POST/PUT de partida, jogador e contribuição continuam sem chave")
    void rotasDoJogoContinuamAbertas() throws Exception {
        String[][] abertas = {
                {"POST", "/partidas"}, {"PUT", "/partidas/5"},
                {"POST", "/jogadores"}, {"PUT", "/jogadores/3"},
                {"POST", "/contribuicoes/gerar-lote"},
        };
        for (String[] r : abertas) {
            MockFilterChain chain = new MockFilterChain();
            executar(filtro, new MockHttpServletRequest(r[0], r[1]), chain);
            assertNotNull(chain.getRequest(), r[0] + " " + r[1] + " deveria passar sem chave");
        }
    }

    @Test
    @DisplayName("Virada e alterações de temporada exigem chave (inclusive com barra extra)")
    void rotasDeTemporadaProtegidas() throws Exception {
        String[][] protegidas = {
                {"POST", "/temporadas/virada"}, {"POST", "/temporadas"}, {"PUT", "/temporadas/2026"},
                {"POST", "/temporadas/virada/"}, {"POST", "//temporadas//virada"},
        };
        for (String[] r : protegidas) {
            MockFilterChain chain = new MockFilterChain();
            assertBarrado(executar(filtro, new MockHttpServletRequest(r[0], r[1]), chain), chain);
        }
    }

    @Test
    @DisplayName("POST e PUT de despesas exigem chave (inclusive com barra extra); GET continua aberto")
    void rotasDeDespesaProtegidas() throws Exception {
        String[][] protegidas = {
                {"POST", "/despesas"}, {"POST", "/despesas/"}, {"POST", "//despesas"},
                {"PUT", "/despesas/7"}, {"PUT", "//despesas//7/"}, {"DELETE", "/despesas/7"},
        };
        for (String[] r : protegidas) {
            MockFilterChain chain = new MockFilterChain();
            assertBarrado(executar(filtro, new MockHttpServletRequest(r[0], r[1]), chain), chain);
        }

        MockHttpServletRequest comChave = new MockHttpServletRequest("POST", "/despesas");
        comChave.addHeader(ApiKeyFilter.CABECALHO, CHAVE_TESTE);
        MockFilterChain chainComChave = new MockFilterChain();
        executar(filtro, comChave, chainComChave);
        assertNotNull(chainComChave.getRequest(), "POST /despesas com a chave certa deveria passar");

        for (String caminho : new String[] {"/despesas", "/despesas/7", "/despesas/tipos"}) {
            MockFilterChain chain = new MockFilterChain();
            executar(filtro, new MockHttpServletRequest("GET", caminho), chain);
            assertNotNull(chain.getRequest(), "GET " + caminho + " deveria passar sem chave");
        }
    }

    @Test
    @DisplayName("D.M e desconto exigem chave; pagamento, lote e matrizes continuam abertos")
    void rotasDeDmEDescontoProtegidas() throws Exception {
        String[][] protegidas = {
                {"PUT", "/contribuicoes/dm"}, {"PUT", "/contribuicoes/dm/"}, {"PUT", "//contribuicoes//dm"},
                {"DELETE", "/contribuicoes/dm"},
                {"PUT", "/contribuicoes/desconto"}, {"PUT", "/contribuicoes/desconto/"},
                {"DELETE", "/contribuicoes/desconto"},
        };
        for (String[] r : protegidas) {
            MockFilterChain chain = new MockFilterChain();
            assertBarrado(executar(filtro, new MockHttpServletRequest(r[0], r[1]), chain), chain);
        }

        MockHttpServletRequest comChave = new MockHttpServletRequest("PUT", "/contribuicoes/desconto");
        comChave.addHeader(ApiKeyFilter.CABECALHO, CHAVE_TESTE);
        MockFilterChain chainComChave = new MockFilterChain();
        executar(filtro, comChave, chainComChave);
        assertNotNull(chainComChave.getRequest(), "PUT /contribuicoes/desconto com a chave certa deveria passar");

        String[][] abertas = {
                {"POST", "/contribuicoes"}, {"POST", "/contribuicoes/gerar-lote"},
                {"GET", "/contribuicoes"}, {"GET", "/contribuicoes/detalhada"},
        };
        for (String[] r : abertas) {
            MockFilterChain chain = new MockFilterChain();
            executar(filtro, new MockHttpServletRequest(r[0], r[1]), chain);
            assertNotNull(chain.getRequest(), r[0] + " " + r[1] + " deveria passar sem chave");
        }
    }

    @Test
    @DisplayName("Caixa: todas as rotas exigem chave, inclusive os GET e com barra extra")
    void rotasDoCaixaProtegidas() throws Exception {
        String[][] protegidas = {
                {"GET", "/caixa/saldo"}, {"GET", "/caixa/resumo"}, {"GET", "/caixa/prestacao-contas"},
                {"GET", "/caixa"}, {"GET", "/caixa/"}, {"GET", "//caixa//saldo/"}, {"POST", "/caixa/saldo"},
        };
        for (String[] r : protegidas) {
            MockFilterChain chain = new MockFilterChain();
            assertBarrado(executar(filtro, new MockHttpServletRequest(r[0], r[1]), chain), chain);
        }

        MockHttpServletRequest chaveErrada = new MockHttpServletRequest("GET", "/caixa/saldo");
        chaveErrada.addHeader(ApiKeyFilter.CABECALHO, "chave-errada");
        MockFilterChain chainErrada = new MockFilterChain();
        assertBarrado(executar(filtro, chaveErrada, chainErrada), chainErrada);

        MockHttpServletRequest comChave = new MockHttpServletRequest("GET", "/caixa/saldo");
        comChave.addHeader(ApiKeyFilter.CABECALHO, CHAVE_TESTE);
        MockFilterChain chainComChave = new MockFilterChain();
        executar(filtro, comChave, chainComChave);
        assertNotNull(chainComChave.getRequest(), "GET /caixa/saldo com a chave certa deveria passar");

        // Rota parecida, mas que não é do caixa, continua aberta
        MockFilterChain chainOutra = new MockFilterChain();
        executar(filtro, new MockHttpServletRequest("GET", "/caixas"), chainOutra);
        assertNotNull(chainOutra.getRequest());
    }

    @Test
    @DisplayName("Relatórios e exportações para Excel exigem a chave, inclusive nos GET")
    void rotasDeRelatorioProtegidas() throws Exception {
        String[][] protegidas = {
                {"GET", "/relatorios/despesas"}, {"GET", "/relatorios/despesas/excel"},
                {"GET", "/relatorios/inadimplentes"}, {"GET", "/relatorios/inadimplentes/excel"},
                {"GET", "/relatorios"}, {"GET", "//relatorios//inadimplentes/"},
                {"GET", "/caixa/resumo/excel"},
        };
        for (String[] r : protegidas) {
            MockFilterChain chain = new MockFilterChain();
            assertBarrado(executar(filtro, new MockHttpServletRequest(r[0], r[1]), chain), chain);
        }

        MockHttpServletRequest comChave = new MockHttpServletRequest("GET", "/relatorios/inadimplentes/excel");
        comChave.addHeader(ApiKeyFilter.CABECALHO, CHAVE_TESTE);
        MockFilterChain chainComChave = new MockFilterChain();
        executar(filtro, comChave, chainComChave);
        assertNotNull(chainComChave.getRequest(), "com a chave certa deveria passar");

        // A pesquisa de despesas (GET /despesas) continua aberta
        MockFilterChain chainDespesas = new MockFilterChain();
        executar(filtro, new MockHttpServletRequest("GET", "/despesas"), chainDespesas);
        assertNotNull(chainDespesas.getRequest());
    }

    @Test
    @DisplayName("Mensalidade: valores, prévia e reajuste exigem a chave; só o GET da vigente é aberto")
    void rotasDeMensalidade() throws Exception {
        String[][] protegidas = {
                {"GET", "/mensalidade/valores"}, {"GET", "/mensalidade/reajuste/previa"},
                {"POST", "/mensalidade/reajuste"}, {"POST", "//mensalidade//reajuste/"},
                {"GET", "/mensalidade"}, {"POST", "/mensalidade/vigente"}, {"PUT", "/mensalidade/valores"},
        };
        for (String[] r : protegidas) {
            MockFilterChain chain = new MockFilterChain();
            assertBarrado(executar(filtro, new MockHttpServletRequest(r[0], r[1]), chain), chain);
        }

        MockHttpServletRequest comChave = new MockHttpServletRequest("POST", "/mensalidade/reajuste");
        comChave.addHeader(ApiKeyFilter.CABECALHO, CHAVE_TESTE);
        MockFilterChain chainComChave = new MockFilterChain();
        executar(filtro, comChave, chainComChave);
        assertNotNull(chainComChave.getRequest(), "POST /mensalidade/reajuste com a chave certa deveria passar");

        for (String caminho : new String[] {"/mensalidade/vigente", "//mensalidade/vigente/"}) {
            MockFilterChain chain = new MockFilterChain();
            executar(filtro, new MockHttpServletRequest("GET", caminho), chain);
            assertNotNull(chain.getRequest(), "GET " + caminho + " deveria passar sem chave");
        }
    }

    @Test
    @DisplayName("Chave não configurada → 401 nas rotas protegidas (falha fechada)")
    void semChaveConfigurada() throws Exception {
        ApiKeyFilter semChave = new ApiKeyFilter("");

        MockHttpServletRequest delete = new MockHttpServletRequest("DELETE", "/temporadas/2026");
        delete.addHeader(ApiKeyFilter.CABECALHO, "");
        MockFilterChain chain1 = new MockFilterChain();
        assertBarrado(executar(semChave, delete, chain1), chain1);

        MockFilterChain chain2 = new MockFilterChain();
        assertBarrado(executar(semChave, new MockHttpServletRequest("POST", "/temporadas/virada"), chain2), chain2);

        // As rotas abertas seguem funcionando mesmo sem chave configurada.
        MockFilterChain chain3 = new MockFilterChain();
        executar(semChave, new MockHttpServletRequest("GET", "/temporadas/vigente"), chain3);
        assertNotNull(chain3.getRequest());
    }
}
