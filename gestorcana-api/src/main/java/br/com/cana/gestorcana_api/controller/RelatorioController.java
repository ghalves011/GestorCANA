package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO;
import br.com.cana.gestorcana_api.dto.RelatorioInadimplentesDTO;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.service.ExportacaoExcelService;
import br.com.cana.gestorcana_api.service.InadimplenciaService;
import br.com.cana.gestorcana_api.service.RelatorioDespesaService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;

/**
 * Relatórios financeiros: despesas (RF17-RF19) e inadimplentes, em JSON para as telas
 * e em Excel (.xlsx) para baixar.
 * TODAS as rotas, inclusive os GET, exigem a chave X-API-KEY: são dados financeiros e
 * pessoais (ver ApiKeyFilter).
 *
 * Erros de validação respondem 400 com { "erros": { "campo": "mensagem" } }, como no caixa.
 */
@RestController
@RequestMapping("/relatorios")
public class RelatorioController {

    private final RelatorioDespesaService despesaService;
    private final InadimplenciaService inadimplenciaService;
    private final ExportacaoExcelService excelService;

    public RelatorioController(RelatorioDespesaService despesaService, InadimplenciaService inadimplenciaService,
                               ExportacaoExcelService excelService) {
        this.despesaService = despesaService;
        this.inadimplenciaService = inadimplenciaService;
        this.excelService = excelService;
    }

    /**
     * Despesas do período: ano e mes = o mês; só o ano = o ano inteiro; nenhum = geral.
     * tipo (opcional): um valor de GET /despesas/tipos, ex.: MANUTENCAO_CAMPO.
     */
    @GetMapping("/despesas")
    public RelatorioDespesasDTO despesas(@RequestParam(required = false) Integer ano,
                                         @RequestParam(required = false) Integer mes,
                                         @RequestParam(required = false) TipoDespesa tipo) {
        return despesaService.relatorio(ano, mes, tipo);
    }

    /** O mesmo relatório em .xlsx: Despesas_2026-11.xlsx, Despesas_2026.xlsx ou Despesas_geral.xlsx. */
    @GetMapping("/despesas/excel")
    public ResponseEntity<byte[]> despesasExcel(@RequestParam(required = false) Integer ano,
                                                @RequestParam(required = false) Integer mes,
                                                @RequestParam(required = false) TipoDespesa tipo) {
        RelatorioDespesasDTO r = despesaService.relatorio(ano, mes, tipo);
        return RespostaPlanilha.de(excelService.despesas(r),
                "Despesas_" + RelatorioDespesaService.sufixoArquivo(r) + ".xlsx");
    }

    /** Inadimplentes do ano até "ateMes". Sem filtros: até o último mês já vencido (dia 10, RN18). */
    @GetMapping("/inadimplentes")
    public RelatorioInadimplentesDTO inadimplentes(@RequestParam(required = false) Integer ano,
                                                   @RequestParam(required = false) Integer ateMes) {
        return inadimplenciaService.relatorio(ano, ateMes);
    }

    /** O mesmo relatório em .xlsx: Inadimplentes_ate_2026-11.xlsx. */
    @GetMapping("/inadimplentes/excel")
    public ResponseEntity<byte[]> inadimplentesExcel(@RequestParam(required = false) Integer ano,
                                                     @RequestParam(required = false) Integer ateMes) {
        RelatorioInadimplentesDTO r = inadimplenciaService.relatorio(ano, ateMes);
        return RespostaPlanilha.de(excelService.inadimplentes(r), InadimplenciaService.nomeArquivo(r));
    }

    // --- Erros (só deste controller) ---

    @ExceptionHandler(ValidacaoException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarValidacao(ValidacaoException e) {
        return badRequest(e.getErros());
    }

    /** ?ano=abc, ?mes=nov ou ?tipo=QUALQUER */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Map<String, String>>> tratarParametroInvalido(MethodArgumentTypeMismatchException e) {
        String mensagem = TipoDespesa.class.equals(e.getRequiredType())
                ? "Tipo de despesa inválido."
                : "Valor inválido. Use somente números.";
        return badRequest(Map.of(e.getName(), mensagem));
    }

    private static ResponseEntity<Map<String, Map<String, String>>> badRequest(Map<String, String> erros) {
        return ResponseEntity.badRequest().body(Map.of("erros", erros));
    }
}
