package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.dto.PrestacaoContasDTO;
import br.com.cana.gestorcana_api.dto.ResumoCaixaDTO;
import br.com.cana.gestorcana_api.dto.SaldoCaixaDTO;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.service.CaixaService;
import br.com.cana.gestorcana_api.service.ExportacaoExcelService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;

/**
 * Caixa da associação (RF20, RF21, RF31) e a exportação do resumo do ano para Excel (RF19).
 * TODAS as rotas, inclusive os GET, exigem a chave X-API-KEY: o saldo é informação
 * da diretoria (ver ApiKeyFilter).
 *
 * Erros de validação respondem 400 com { "erros": { "campo": "mensagem" } },
 * no mesmo formato das despesas. Os @ExceptionHandler abaixo valem SÓ para este controller.
 */
@RestController
@RequestMapping("/caixa")
public class CaixaController {

    private final CaixaService service;
    private final ExportacaoExcelService excelService;

    public CaixaController(CaixaService service, ExportacaoExcelService excelService) {
        this.service = service;
        this.excelService = excelService;
    }

    /** Saldo acumulado desde o início (RF20). */
    @GetMapping("/saldo")
    public SaldoCaixaDTO saldo() {
        return service.saldo();
    }

    /** Resumo mês a mês do ano (RF21): entradas pelo mês de referência, saídas pela data da despesa. */
    @GetMapping("/resumo")
    public ResumoCaixaDTO resumo(@RequestParam int ano) {
        return service.resumo(ano);
    }

    /** O resumo do ano em Excel (.xlsx): Caixa_2026.xlsx. */
    @GetMapping("/resumo/excel")
    public ResponseEntity<byte[]> resumoExcel(@RequestParam int ano) {
        ResumoCaixaDTO resumo = service.resumo(ano);
        return RespostaPlanilha.de(excelService.caixa(resumo), "Caixa_" + ano + ".xlsx");
    }

    /** Texto da prestação de contas de um mês já finalizado (RF31). 400 para o mês atual e os futuros. */
    @GetMapping("/prestacao-contas")
    public PrestacaoContasDTO prestacaoContas(@RequestParam int ano, @RequestParam int mes) {
        return service.prestacaoContas(ano, mes);
    }

    // --- Erros (só deste controller) ---

    @ExceptionHandler(ValidacaoException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarValidacao(ValidacaoException e) {
        return badRequest(e.getErros());
    }

    /** ?ano=abc ou ?mes=nov */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarParametroInvalido(MethodArgumentTypeMismatchException e) {
        return badRequest(Map.of(e.getName(), "Valor inválido. Use somente números."));
    }

    /** Faltou ?ano= ou ?mes= */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarParametroAusente(MissingServletRequestParameterException e) {
        return badRequest(Map.of(e.getParameterName(), "Informe o parâmetro " + e.getParameterName() + "."));
    }

    private static ResponseEntity<Map<String, Map<String, String>>> badRequest(Map<String, String> erros) {
        return ResponseEntity.badRequest().body(Map.of("erros", erros));
    }
}
