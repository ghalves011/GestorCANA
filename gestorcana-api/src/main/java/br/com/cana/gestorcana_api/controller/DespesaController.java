package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.dto.DespesaDTO;
import br.com.cana.gestorcana_api.dto.DespesaRequestDTO;
import br.com.cana.gestorcana_api.dto.TipoDespesaDTO;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.service.DespesaService;
import com.fasterxml.jackson.databind.JsonMappingException;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Despesas (RF13-RF16).
 * POST e PUT exigem a chave X-API-KEY, assim como todo DELETE (ver ApiKeyFilter).
 *
 * Erros de validação respondem 400 com { "erros": { "campo": "mensagem" } }.
 * Os @ExceptionHandler abaixo valem SÓ para este controller (não é um handler global).
 */
@RestController
@RequestMapping("/despesas")
public class DespesaController {

    static final String NAO_ENCONTRADA = "Despesa não encontrada.";

    private final DespesaService service;

    public DespesaController(DespesaService service) {
        this.service = service;
    }

    /** Sem filtro: o mês atual (fuso de São Paulo). Datas no formato AAAA-MM-DD. */
    @GetMapping
    public List<DespesaDTO> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        return service.listar(inicio, fim);
    }

    @GetMapping("/tipos")
    public List<TipoDespesaDTO> listarTipos() {
        return service.listarTipos();
    }

    @GetMapping("/{id:\\d+}")
    public ResponseEntity<?> buscarPorId(@PathVariable Integer id) {
        return service.buscarPorId(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(DespesaController::naoEncontrada);
    }

    @PostMapping
    public ResponseEntity<DespesaDTO> criar(@Valid @RequestBody DespesaRequestDTO dados) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(dados));
    }

    @PutMapping("/{id:\\d+}")
    public ResponseEntity<?> atualizar(@PathVariable Integer id, @Valid @RequestBody DespesaRequestDTO dados) {
        return service.atualizar(id, dados)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(DespesaController::naoEncontrada);
    }

    /** Exclusão física (RN14). A confirmação é feita nas telas. */
    @DeleteMapping("/{id:\\d+}")
    public ResponseEntity<?> excluir(@PathVariable Integer id) {
        if (service.excluir(id)) {
            return ResponseEntity.noContent().build();
        }
        return naoEncontrada();
    }

    private static ResponseEntity<?> naoEncontrada() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("mensagem", NAO_ENCONTRADA));
    }

    // --- Erros de validação (só deste controller) ---

    /** Bean Validation do DespesaRequestDTO: uma mensagem por campo. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarCamposInvalidos(MethodArgumentNotValidException e) {
        Map<String, String> erros = new LinkedHashMap<>();
        for (FieldError fe : e.getBindingResult().getFieldErrors()) {
            erros.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        return badRequest(erros);
    }

    /** Regras validadas no service (descrição para OUTROS, data futura, período). */
    @ExceptionHandler(ValidacaoException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarValidacao(ValidacaoException e) {
        return badRequest(e.getErros());
    }

    /** JSON que nem chega a virar DTO: tipo fora do enum, data mal escrita, quantidade 1.5... */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarJsonInvalido(HttpMessageNotReadableException e) {
        String campo = null;
        if (e.getCause() instanceof JsonMappingException jme && !jme.getPath().isEmpty()) {
            campo = jme.getPath().get(jme.getPath().size() - 1).getFieldName();
        }
        String mensagem = switch (campo == null ? "" : campo) {
            case "tipo" -> "Tipo de despesa inválido.";
            case "data" -> "Data inválida. Use o formato AAAA-MM-DD.";
            case "quantidade" -> "A quantidade deve ser um número inteiro.";
            case "valorUnitario" -> "Valor unitário inválido.";
            default -> "Dados da despesa em formato inválido.";
        };
        return badRequest(Map.of(campo != null ? campo : "corpo", mensagem));
    }

    /** Parâmetro de URL inválido, por exemplo ?inicio=31/12/2026. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarParametroInvalido(MethodArgumentTypeMismatchException e) {
        String mensagem = LocalDate.class.equals(e.getRequiredType())
                ? "Data inválida. Use o formato AAAA-MM-DD."
                : "Valor inválido.";
        return badRequest(Map.of(e.getName(), mensagem));
    }

    private static ResponseEntity<Map<String, Map<String, String>>> badRequest(Map<String, String> erros) {
        return ResponseEntity.badRequest().body(Map.of("erros", erros));
    }
}
