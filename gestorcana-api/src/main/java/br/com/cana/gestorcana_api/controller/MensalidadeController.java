package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.dto.MensalidadeVigenteDTO;
import br.com.cana.gestorcana_api.dto.PreviaReajusteDTO;
import br.com.cana.gestorcana_api.dto.ValorMensalidadeDTO;
import br.com.cana.gestorcana_api.exception.DescontosAConfirmarException;
import br.com.cana.gestorcana_api.exception.RecursoNaoEncontradoException;
import br.com.cana.gestorcana_api.exception.RegraNegocioException;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.service.MensalidadeService;
import br.com.cana.gestorcana_api.util.MesUtil;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Valor da mensalidade com vigência e reajuste (V7).
 *
 * GET /mensalidade/vigente é ABERTO (só o valor e desde quando vale; a tela de Contribuições usa).
 * GET /mensalidade/valores, a prévia e o reajuste exigem a chave X-API-KEY (ver ApiKeyFilter).
 *
 * Erros em texto simples: 400 (dado inválido), 404 (sem valor cadastrado), 409 (temporada
 * encerrada, RN02). O 409 dos descontos que quitariam meses vem em JSON:
 * { "mensagem": "...", "quitadosPorDesconto": [ ... ] }.
 * Os @ExceptionHandler abaixo valem SÓ para este controller.
 */
@RestController
@RequestMapping("/mensalidade")
public class MensalidadeController {

    private final MensalidadeService mensalidadeService;

    public MensalidadeController(MensalidadeService mensalidadeService) {
        this.mensalidadeService = mensalidadeService;
    }

    /** Valor vigente no mês pedido. Sem nenhuma vigência até ali: 404. */
    @GetMapping("/vigente")
    public MensalidadeVigenteDTO vigente(@RequestParam int ano, @RequestParam int mes) {
        return mensalidadeService.vigencia(ano, mes)
                .map(MensalidadeVigenteDTO::de)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Não há valor de mensalidade cadastrado para " + MesUtil.referencia(mes, ano) + "."));
    }

    /** Todas as vigências, da mais antiga para a mais recente. */
    @GetMapping("/valores")
    public List<ValorMensalidadeDTO> valores() {
        return mensalidadeService.listar();
    }

    /** Não grava nada: o que o reajuste faria. valor aceita "60", "60.00" ou "60,00". */
    @GetMapping("/reajuste/previa")
    public PreviaReajusteDTO previa(@RequestParam(required = false) Integer ano,
                                    @RequestParam(required = false) Integer mesInicio,
                                    @RequestParam(required = false) String valor) {
        return mensalidadeService.previa(ano, mesInicio, decimal(valor));
    }

    /** Corpo: { "ano": 2026, "mesInicio": 7, "valor": 60.00, "confirmarDescontos": false } */
    @PostMapping("/reajuste")
    public PreviaReajusteDTO reajustar(@RequestBody(required = false) Map<String, Object> payload) {
        Map<String, Object> corpo = payload == null ? Map.of() : payload;
        Object valor = corpo.get("valor");
        return mensalidadeService.reajustar(
                inteiro(corpo, "ano"),
                inteiro(corpo, "mesInicio"),
                decimal(valor == null ? null : valor.toString()),
                Boolean.TRUE.equals(corpo.get("confirmarDescontos"))
                        || "true".equalsIgnoreCase(String.valueOf(corpo.get("confirmarDescontos"))));
    }

    // --- Leitura do corpo ---

    /** Ausente vira null (o service responde 400 com a mensagem do campo). */
    private static Integer inteiro(Map<String, Object> corpo, String campo) {
        Object v = corpo.get(campo);
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.valueOf(v.toString().trim());
        } catch (NumberFormatException e) {
            throw new ValidacaoException(Map.of(campo, "Campo " + campo + " inválido."));
        }
    }

    private static BigDecimal decimal(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(texto.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            throw new ValidacaoException(Map.of("valor", "Valor da mensalidade inválido."));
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

    @ExceptionHandler(DescontosAConfirmarException.class)
    public ResponseEntity<Map<String, Object>> tratarDescontos(DescontosAConfirmarException e) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("mensagem", e.getMessage());
        corpo.put("quitadosPorDesconto", e.getQuitadosPorDesconto());
        return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON).body(corpo);
    }

    private static ResponseEntity<String> texto(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status)
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .body(mensagem);
    }
}
