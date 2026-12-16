package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.dto.LinhaContribuicaoDTO;
import br.com.cana.gestorcana_api.dto.MesContribuicaoDTO;
import br.com.cana.gestorcana_api.exception.RecursoNaoEncontradoException;
import br.com.cana.gestorcana_api.exception.RegraNegocioException;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.service.ContribuicaoService;
import br.com.cana.gestorcana_api.service.RegraTemporada;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Contribuições mensais.
 *
 * D.M e desconto (PUT /contribuicoes/dm, PUT /contribuicoes/desconto e os DELETE)
 * exigem a chave X-API-KEY (ver ApiKeyFilter).
 *
 * Erros dos endpoints de D.M e desconto respondem com texto simples:
 * 400 (valor inválido), 404 (mês sem cobrança) e 409 (situação não permite).
 * O pagamento (POST /contribuicoes) responde 409 também quando o mês não tem lote (RF29):
 * ali o pedido é uma ação que a situação atual (lote não gerado) não permite.
 * Os @ExceptionHandler abaixo valem SÓ para este controller.
 */
@RestController
@RequestMapping("/contribuicoes")
public class ContribuicaoController {

    private final ContribuicaoService contribuicaoService;
    private final RegraTemporada regraTemporada;

    // Injeta os Services gerenciados pelo Spring
    public ContribuicaoController(ContribuicaoService contribuicaoService, RegraTemporada regraTemporada) {
        this.contribuicaoService = contribuicaoService;
        this.regraTemporada = regraTemporada;
    }

    /** Formato antigo (booleans), mantido para os clientes já instalados. */
    @GetMapping
    public List<Object[]> obterMatrizContribuicoes(
            @RequestParam(required = false) Integer ano,
            @RequestParam(required = false) Integer temporada,
            @RequestParam(required = false, defaultValue = "") String busca) {
        return contribuicaoService.obterMatrizContribuicoes(anoDaConsulta(ano, temporada), busca);
    }

    /** Matriz com situação (PENDENTE, PAGO, DM), desconto e valores de cada mês. */
    @GetMapping("/detalhada")
    public List<LinhaContribuicaoDTO> obterMatrizDetalhada(
            @RequestParam(required = false) Integer ano,
            @RequestParam(required = false) Integer temporada,
            @RequestParam(required = false, defaultValue = "") String busca) {
        return contribuicaoService.obterMatrizDetalhada(anoDaConsulta(ano, temporada), busca);
    }

    /**
     * "ano" é o parâmetro dos clientes já instalados e "temporada" o padrão das outras
     * consultas; são o mesmo valor, porque o id da temporada é o ano. Sem nenhum, a vigente.
     */
    private int anoDaConsulta(Integer ano, Integer temporada) {
        return regraTemporada.idOuVigente(ano != null ? ano : temporada);
    }

    /**
     * Registra o pagamento (RF29). Corpo: { "jogadorId": 1, "mes": 3, "ano": 2026 }.
     * O "valor" que os clientes ainda mandam é aceito e ignorado: a API grava o valor devido.
     * Sem o lote do mês: 409 "Lote não gerado para este jogador...", nada é gravado.
     */
    @PostMapping
    public ResponseEntity<String> registrarPagamento(@RequestBody Map<String, Object> payload) {
        int jogadorId = ((Number) payload.get("jogadorId")).intValue();
        int mes = ((Number) payload.get("mes")).intValue();
        int ano = ((Number) payload.get("ano")).intValue();

        String resultado = contribuicaoService.registrarPagamento(jogadorId, mes, ano);
        return ResponseEntity.ok(resultado);
    }

    /**
     * Lote do ano. Corpo: { "ano": 2026 }. A mensalidade de cada mês é a vigente (GET /mensalidade/vigente);
     * o "valor" que os clientes antigos ainda mandam é aceito e ignorado.
     * Mês sem valor de mensalidade cadastrado: 409 com a mensagem, nada é gravado.
     */
    @PostMapping("/gerar-lote")
    public ResponseEntity<String> gerarLoteAnual(@RequestBody Map<String, Object> payload) {
        int ano = inteiro(payload, "ano");

        String resultado = contribuicaoService.gerarLoteAnual(ano);
        return ResponseEntity.ok(resultado);
    }

    @GetMapping("/recibo")
    public ResponseEntity<String> obterTextoRecibo(
            @RequestParam int jogadorId,
            @RequestParam int mes,
            @RequestParam int ano) {
        String recibo = contribuicaoService.obterTextoRecibo(jogadorId, mes, ano);
        return ResponseEntity.ok(recibo);
    }

    /** Estorno: o mês volta para PENDENTE (o desconto é mantido). */
    @DeleteMapping
    public ResponseEntity<String> excluirPagamento(
            @RequestParam int jogadorId,
            @RequestParam int mes,
            @RequestParam int ano) {
        String resultado = contribuicaoService.excluirPagamento(jogadorId, mes, ano);
        return ResponseEntity.ok(resultado);
    }

    @GetMapping("/pode-jogar/{jogadorId}")
    public ResponseEntity<Boolean> podeJogar(@PathVariable int jogadorId) {
        return ResponseEntity.ok(contribuicaoService.podeJogar(jogadorId));
    }

    // --- D.M (RF28, RN20) ---

    /** Corpo: { "jogadorId": 1, "mes": 3, "ano": 2026 } */
    @PutMapping("/dm")
    public ResponseEntity<MesContribuicaoDTO> marcarDm(@RequestBody Map<String, Object> payload) {
        return ResponseEntity.ok(contribuicaoService.marcarDm(
                inteiro(payload, "jogadorId"), inteiro(payload, "mes"), inteiro(payload, "ano")));
    }

    @DeleteMapping("/dm")
    public ResponseEntity<MesContribuicaoDTO> removerDm(
            @RequestParam int jogadorId,
            @RequestParam int mes,
            @RequestParam int ano) {
        return ResponseEntity.ok(contribuicaoService.removerDm(jogadorId, mes, ano));
    }

    // --- Desconto (RN21) ---

    /** Corpo: { "jogadorId": 1, "mes": 3, "ano": 2026, "desconto": 20.00 } */
    @PutMapping("/desconto")
    public ResponseEntity<MesContribuicaoDTO> aplicarDesconto(@RequestBody Map<String, Object> payload) {
        return ResponseEntity.ok(contribuicaoService.aplicarDesconto(
                inteiro(payload, "jogadorId"), inteiro(payload, "mes"), inteiro(payload, "ano"),
                decimal(payload, "desconto")));
    }

    @DeleteMapping("/desconto")
    public ResponseEntity<MesContribuicaoDTO> removerDesconto(
            @RequestParam int jogadorId,
            @RequestParam int mes,
            @RequestParam int ano) {
        return ResponseEntity.ok(contribuicaoService.removerDesconto(jogadorId, mes, ano));
    }

    // --- Leitura do corpo ---

    private static int inteiro(Map<String, Object> payload, String campo) {
        Object v = payload == null ? null : payload.get(campo);
        if (!(v instanceof Number n)) {
            throw new ValidacaoException(Map.of(campo, "Campo " + campo + " obrigatório."));
        }
        return n.intValue();
    }

    /** Aceita número ou texto ("20,00" / "20.00"); ausente vira null (o service responde 400). */
    private static BigDecimal decimal(Map<String, Object> payload, String campo) {
        Object v = payload == null ? null : payload.get(campo);
        if (v == null) {
            return null;
        }
        try {
            return new BigDecimal(v.toString().trim().replace(",", "."));
        } catch (NumberFormatException e) {
            throw new ValidacaoException(Map.of(campo, "Valor do desconto inválido."));
        }
    }

    // --- Erros (só deste controller) ---

    @ExceptionHandler(ValidacaoException.class)
    public ResponseEntity<String> tratarValidacao(ValidacaoException e) {
        return texto(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    public ResponseEntity<String> tratarNaoEncontrado(RecursoNaoEncontradoException e) {
        return texto(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(RegraNegocioException.class)
    public ResponseEntity<String> tratarRegraNegocio(RegraNegocioException e) {
        return texto(HttpStatus.CONFLICT, e.getMessage());
    }

    private static ResponseEntity<String> texto(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status)
                .contentType(new MediaType(MediaType.TEXT_PLAIN, java.nio.charset.StandardCharsets.UTF_8))
                .body(mensagem);
    }
}
