package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
import br.com.cana.gestorcana_api.service.ExportacaoExcelService;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * /relatorios/** e /caixa/resumo/excel com o contexto completo (filtro da chave + controller + banco de teste).
 */
@SpringBootTest
@TestPropertySource(properties = "gestorcana.api-key=chave-de-teste")
@AutoConfigureMockMvc
@Transactional
class RelatorioControllerTest {

    // Valor falso, só para teste. Nunca use a chave real aqui.
    private static final String CHAVE = "chave-de-teste";
    private static final int ANO = 2094;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private DespesaRepository despesaRepository;

    private void despesa(String nome, TipoDespesa tipo, int quantidade, String unitario, LocalDate data) {
        Despesa d = new Despesa();
        d.setNome(nome);
        d.setData(data);
        d.setTipo(tipo);
        d.setQuantidade(quantidade);
        d.setValorUnitario(new BigDecimal(unitario));
        despesaRepository.saveAndFlush(d);
    }

    @Test
    @DisplayName("Sem a chave (ou com a errada) → 401 em todos os relatórios e exportações, inclusive GET")
    void semChave401() throws Exception {
        String[] rotas = {
                "/relatorios/despesas?ano=2026&mes=11",
                "/relatorios/despesas/excel?ano=2026",
                "/relatorios/inadimplentes",
                "/relatorios/inadimplentes/excel",
                "/caixa/resumo/excel?ano=2026",
        };
        for (String rota : rotas) {
            mockMvc.perform(get(rota)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(rota).header("X-API-KEY", "chave-errada")).andExpect(status().isUnauthorized());
        }
    }

    @Test
    @DisplayName("JSON das despesas: lista, subtotal por tipo e total")
    void despesasJson() throws Exception {
        despesa("Rede", TipoDespesa.MANUTENCAO_CAMPO, 1, "1000.00", LocalDate.of(ANO, 11, 5));
        despesa("Cal", TipoDespesa.MANUTENCAO_CAMPO, 2, "30.00", LocalDate.of(ANO, 11, 10));
        despesa("Bolas", TipoDespesa.MATERIAL_ESPORTIVO, 3, "120.00", LocalDate.of(ANO, 11, 2));

        mockMvc.perform(get("/relatorios/despesas").header("X-API-KEY", CHAVE)
                        .param("ano", String.valueOf(ANO)).param("mes", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo").value("MES"))
                .andExpect(jsonPath("$.descricao").value("Novembro/" + ANO))
                .andExpect(jsonPath("$.despesas", hasSize(3)))
                .andExpect(jsonPath("$.despesas[0].nome").value("Bolas"))
                .andExpect(jsonPath("$.subtotais[0].tipoRotulo").value("Manutenção do campo"))
                .andExpect(jsonPath("$.subtotais[0].total").value(1060.00))
                .andExpect(jsonPath("$.quantidade").value(3))
                .andExpect(jsonPath("$.total").value(1420.00));

        mockMvc.perform(get("/relatorios/despesas").header("X-API-KEY", CHAVE)
                        .param("ano", String.valueOf(ANO)).param("tipo", "MATERIAL_ESPORTIVO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo").value("ANO"))
                .andExpect(jsonPath("$.tipoRotulo").value("Material esportivo"))
                .andExpect(jsonPath("$.total").value(360.00));
    }

    @Test
    @DisplayName("Excel das despesas: Content-Type do .xlsx, nome do arquivo e a planilha abre no POI")
    void despesasExcel() throws Exception {
        despesa("Rede", TipoDespesa.MANUTENCAO_CAMPO, 1, "1000.00", LocalDate.of(ANO, 11, 5));

        MvcResult res = mockMvc.perform(get("/relatorios/despesas/excel").header("X-API-KEY", CHAVE)
                        .param("ano", String.valueOf(ANO)).param("mes", "11"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(ExportacaoExcelService.CONTENT_TYPE))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"Despesas_" + ANO + "-11.xlsx\""))
                .andReturn();

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(res.getResponse().getContentAsByteArray()))) {
            Sheet s = wb.getSheet("Despesas");
            assertEquals("Despesas — Novembro/" + ANO, s.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Rede", s.getRow(4).getCell(1).getStringCellValue());
            assertEquals(CellType.NUMERIC, s.getRow(5).getCell(5).getCellType());
            assertEquals(1000.0, s.getRow(5).getCell(5).getNumericCellValue(), 0.001);
            assertNotNull(wb.getSheet("Por tipo"));
        }

        mockMvc.perform(get("/relatorios/despesas/excel").header("X-API-KEY", CHAVE).param("ano", String.valueOf(ANO)))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("Despesas_" + ANO + ".xlsx")));
        mockMvc.perform(get("/relatorios/despesas/excel").header("X-API-KEY", CHAVE))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("Despesas_geral.xlsx")));
    }

    @Test
    @DisplayName("Inadimplentes: JSON com os totais e o .xlsx com o nome Inadimplentes_ate_AAAA-MM")
    void inadimplentes() throws Exception {
        mockMvc.perform(get("/relatorios/inadimplentes").header("X-API-KEY", CHAVE).param("ano", "2025"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ano").value(2025))
                .andExpect(jsonPath("$.ateMes").value(12))
                .andExpect(jsonPath("$.referencia").value("Dezembro/2025"))
                .andExpect(jsonPath("$.inadimplentes").isArray())
                .andExpect(jsonPath("$.quantidadeInadimplentes").isNumber())
                .andExpect(jsonPath("$.totalDevido").isNumber());

        MvcResult res = mockMvc.perform(get("/relatorios/inadimplentes/excel").header("X-API-KEY", CHAVE)
                        .param("ano", "2025").param("ateMes", "6"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(ExportacaoExcelService.CONTENT_TYPE))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"Inadimplentes_ate_2025-06.xlsx\""))
                .andReturn();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(res.getResponse().getContentAsByteArray()))) {
            assertEquals("Inadimplentes — até Junho/2025",
                    wb.getSheet("Inadimplentes").getRow(0).getCell(0).getStringCellValue());
        }
    }

    @Test
    @DisplayName("Caixa: .xlsx do resumo do ano com o nome Caixa_AAAA.xlsx")
    void caixaExcel() throws Exception {
        MvcResult res = mockMvc.perform(get("/caixa/resumo/excel").header("X-API-KEY", CHAVE).param("ano", "2026"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(ExportacaoExcelService.CONTENT_TYPE))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Caixa_2026.xlsx\""))
                .andReturn();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(res.getResponse().getContentAsByteArray()))) {
            Sheet s = wb.getSheet("Caixa 2026");
            assertEquals("Caixa — Resumo de 2026", s.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Janeiro", s.getRow(6).getCell(0).getStringCellValue());
            assertEquals(CellType.NUMERIC, s.getRow(18).getCell(4).getCellType());
        }
    }

    @Test
    @DisplayName("Parâmetros inválidos → 400 com a mensagem do campo")
    void validacao() throws Exception {
        mockMvc.perform(get("/relatorios/despesas").header("X-API-KEY", CHAVE).param("mes", "3"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.ano").value("Informe o ano junto com o mês."));
        mockMvc.perform(get("/relatorios/despesas").header("X-API-KEY", CHAVE).param("ano", "2026").param("tipo", "XYZ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.tipo").value("Tipo de despesa inválido."));
        mockMvc.perform(get("/relatorios/inadimplentes").header("X-API-KEY", CHAVE).param("ano", "2100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.ano").value(containsString("venceu")));
        mockMvc.perform(get("/relatorios/inadimplentes/excel").header("X-API-KEY", CHAVE).param("ateMes", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.ateMes").exists());
        mockMvc.perform(get("/caixa/resumo/excel").header("X-API-KEY", CHAVE).param("ano", "1999"))
                .andExpect(status().isBadRequest());
    }
}
