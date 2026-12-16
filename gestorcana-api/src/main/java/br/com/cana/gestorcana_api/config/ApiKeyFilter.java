package br.com.cana.gestorcana_api.config;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Exige o cabeçalho X-API-KEY nas operações perigosas, enquanto o login (v5) não existe.
 *
 * Rotas protegidas:
 * - qualquer DELETE;
 * - POST /temporadas e POST /temporadas/virada;
 * - PUT /temporadas/{id};
 * - POST /despesas e PUT /despesas/{id};
 * - PUT /contribuicoes/dm e PUT /contribuicoes/desconto (D.M e desconto, RF28/RN21);
 * - TODAS as rotas de /caixa/**, inclusive os GET: o saldo é informação da diretoria;
 * - TODAS as rotas de /relatorios/**, inclusive os GET: despesas e inadimplentes (com o
 *   Excel) são dados financeiros e pessoais;
 * - TODAS as rotas de /mensalidade/** (vigências, prévia e reajuste da mensalidade), inclusive
 *   os GET, MENOS o GET /mensalidade/vigente, que fica aberto: só devolve o valor e o mês de
 *   início (nada pessoal) e é usado pela tela de Contribuições.
 *
 * Todas as outras rotas (GETs, partidas, jogadores, pagamento e lote de contribuições)
 * continuam abertas.
 * Se a chave não estiver configurada, as rotas protegidas respondem 401 (falha fechada),
 * mas a aplicação sobe normalmente.
 */
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    public static final String CABECALHO = "X-API-KEY";
    public static final String MENSAGEM_401 = "Chave de acesso inválida ou ausente.";

    private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);

    private final byte[] chaveConfigurada;
    private final UrlPathHelper urlPathHelper = new UrlPathHelper();

    public ApiKeyFilter(@Value("${gestorcana.api-key:}") String chave) {
        String limpa = chave == null ? "" : chave.trim();
        this.chaveConfigurada = limpa.getBytes(StandardCharsets.UTF_8);
    }

    @PostConstruct
    void avisarSeSemChave() {
        if (chaveConfigurada.length == 0) {
            log.warn("gestorcana.api-key não configurada (GESTORCANA_API_KEY vazia): "
                    + "DELETE, as alterações de temporada, o cadastro de despesas, o D.M, o desconto, o caixa, os relatórios "
                    + "e o reajuste da mensalidade "
                    + "vão responder 401.");
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (exigeChave(request) && !chaveValida(request.getHeader(CABECALHO))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write(MENSAGEM_401);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean exigeChave(HttpServletRequest request) {
        String metodo = request.getMethod();
        if ("DELETE".equalsIgnoreCase(metodo)) {
            return true;
        }

        String caminho = normalizar(urlPathHelper.getPathWithinApplication(request));
        // Caixa: qualquer método, inclusive GET (saldo, resumo e prestação de contas)
        if (caminho.equals("/caixa") || caminho.startsWith("/caixa/")) {
            return true;
        }
        // Relatórios (despesas, inadimplentes e os .xlsx): qualquer método, inclusive GET
        if (caminho.equals("/relatorios") || caminho.startsWith("/relatorios/")) {
            return true;
        }
        // Mensalidade (vigências, prévia e reajuste): qualquer método, menos o GET da vigente
        if (caminho.equals("/mensalidade") || caminho.startsWith("/mensalidade/")) {
            return !("GET".equalsIgnoreCase(metodo) && caminho.equals("/mensalidade/vigente"));
        }
        if ("POST".equalsIgnoreCase(metodo)) {
            return caminho.equals("/temporadas") || caminho.equals("/temporadas/virada")
                    || caminho.equals("/despesas") || caminho.startsWith("/despesas/");
        }
        if ("PUT".equalsIgnoreCase(metodo)) {
            return caminho.startsWith("/temporadas/")
                    || caminho.equals("/despesas") || caminho.startsWith("/despesas/")
                    || caminho.equals("/contribuicoes/dm") || caminho.equals("/contribuicoes/desconto");
        }
        return false;
    }

    /** Junta barras repetidas e tira a barra final, para "//temporadas/" não escapar do filtro. */
    private static String normalizar(String caminho) {
        String c = caminho == null ? "" : caminho.replaceAll("/{2,}", "/");
        while (c.length() > 1 && c.endsWith("/")) {
            c = c.substring(0, c.length() - 1);
        }
        return c;
    }

    private boolean chaveValida(String recebida) {
        if (chaveConfigurada.length == 0 || recebida == null) {
            return false;
        }
        // Comparação em tempo constante; nunca usar equals aqui.
        return MessageDigest.isEqual(chaveConfigurada, recebida.trim().getBytes(StandardCharsets.UTF_8));
    }
}
