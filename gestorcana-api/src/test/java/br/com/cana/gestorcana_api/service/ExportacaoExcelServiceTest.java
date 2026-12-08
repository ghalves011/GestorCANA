package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.DespesaDTO;
import br.com.cana.gestorcana_api.dto.InadimplenteDTO;
import br.com.cana.gestorcana_api.dto.InadimplenteDTO.MesDevidoDTO;
import br.com.cana.gestorcana_api.dto.MesCaixaDTO;
import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO;
import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO.SubtotalTipoDespesaDTO;
import br.com.cana.gestorcana_api.dto.RelatorioInadimplentesDTO;
import br.com.cana.gestorcana_api.dto.ResumoCaixaDTO;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * As três planilhas, abertas de volta com o POI: título, data de geração, cabeçalho em negrito
 * e congelado, uma linha de dados, a linha de total e os valores como NÚMERO (não texto).
 */
class ExportacaoExcelServiceTest {

    // 08/12/2026 14:30 em Brasília
    private final ExportacaoExcelService service = new ExportacaoExcelService(
            Clock.fixed(Instant.parse("2026-12-08T17:30:00Z"), ZoneId.of("America/Sao_Paulo")));

    private static Workbook abrir(byte[] xlsx) throws Exception {
        assertTrue(xlsx.length > 0);
        return new XSSFWorkbook(new ByteArrayInputStream(xlsx));
    }

    private static String texto(Sheet s, int linha, int coluna) {
        return s.getRow(linha).getCell(coluna).getStringCellValue();
    }

    private static boolean negrito(Workbook wb, Cell c) {
        return wb.getFontAt(c.getCellStyle().getFontIndex()).getBold();
    }

    /** Valor gravado como número, com o formato de moeda R$ #,##0.00. */
    private static void assertMoeda(String esperado, Cell c) {
        assertEquals(CellType.NUMERIC, c.getCellType(), "o valor deve ser número, não texto");
        assertEquals(new BigDecimal(esperado).doubleValue(), c.getNumericCellValue(), 0.001);
        String formato = c.getCellStyle().getDataFormatString();
        assertTrue(formato.contains("R$") && formato.contains("#,##0.00"), "formato: " + formato);
    }

    /** Título na linha 1, "Gerado em" na linha 2 e o cabeçalho em negrito e congelado. */
    private static void assertTopo(Workbook wb, Sheet s, String titulo, int linhaCabecalho, String... colunas) {
        assertEquals(titulo, texto(s, 0, 0));
        assertTrue(negrito(wb, s.getRow(0).getCell(0)));
        assertEquals("Gerado em 08/12/2026 às 14:30", texto(s, 1, 0));

        Row cab = s.getRow(linhaCabecalho);
        for (int i = 0; i < colunas.length; i++) {
            assertEquals(colunas[i], cab.getCell(i).getStringCellValue());
            assertTrue(negrito(wb, cab.getCell(i)), "cabeçalho em negrito: " + colunas[i]);
            assertTrue(s.getColumnWidth(i) >= 8 * 256, "largura ajustada da coluna " + colunas[i]);
        }
        assertNotNull(s.getPaneInformation(), "o cabeçalho deve estar congelado");
        assertEquals(linhaCabecalho + 1, s.getPaneInformation().getHorizontalSplitPosition());
    }

    // --- Despesas ---

    private static DespesaDTO despesa(int id, String nome, TipoDespesa tipo, LocalDate data, int qtd, String unitario) {
        BigDecimal u = new BigDecimal(unitario);
        return new DespesaDTO(id, nome, null, data, tipo, tipo.getRotulo(), qtd, u,
                u.multiply(BigDecimal.valueOf(qtd)).setScale(2), null, null);
    }

    @Test
    @DisplayName("Despesas: aba Despesas (data como data, valores numéricos, total) e aba Por tipo")
    void despesas() throws Exception {
        List<DespesaDTO> lista = List.of(
                despesa(1, "Rede", TipoDespesa.MANUTENCAO_CAMPO, LocalDate.of(2026, 11, 5), 1, "1000.00"),
                despesa(2, "Cal", TipoDespesa.MANUTENCAO_CAMPO, LocalDate.of(2026, 11, 10), 2, "30.00"),
                despesa(3, "Bolas", TipoDespesa.MATERIAL_ESPORTIVO, LocalDate.of(2026, 11, 20), 3, "120.00"));
        List<SubtotalTipoDespesaDTO> subtotais = List.of(
                new SubtotalTipoDespesaDTO(TipoDespesa.MANUTENCAO_CAMPO, "Manutenção do campo", 2, new BigDecimal("1060.00")),
                new SubtotalTipoDespesaDTO(TipoDespesa.MATERIAL_ESPORTIVO, "Material esportivo", 1, new BigDecimal("360.00")));
        RelatorioDespesasDTO r = new RelatorioDespesasDTO("MES", 2026, 11, "Novembro/2026", null, null,
                lista, subtotais, 3, new BigDecimal("1420.00"));

        try (Workbook wb = abrir(service.despesas(r))) {
            Sheet s = wb.getSheet("Despesas");
            assertNotNull(s);
            assertTopo(wb, s, "Despesas — Novembro/2026", 3, "Data", "Nome", "Tipo", "Qtd", "Valor unitário", "Total");

            Row primeira = s.getRow(4);
            assertTrue(DateUtil.isCellDateFormatted(primeira.getCell(0)), "a data deve ser data do Excel");
            assertEquals(LocalDate.of(2026, 11, 5), primeira.getCell(0).getLocalDateTimeCellValue().toLocalDate());
            assertEquals("dd/mm/yyyy", primeira.getCell(0).getCellStyle().getDataFormatString());
            assertEquals("Rede", primeira.getCell(1).getStringCellValue());
            assertEquals("Manutenção do campo", primeira.getCell(2).getStringCellValue());
            assertEquals(CellType.NUMERIC, primeira.getCell(3).getCellType());
            assertEquals(1, primeira.getCell(3).getNumericCellValue());
            assertMoeda("1000.00", primeira.getCell(4));
            assertMoeda("1000.00", primeira.getCell(5));
            assertMoeda("60.00", s.getRow(5).getCell(5));

            Row total = s.getRow(7);
            assertEquals("Total", total.getCell(0).getStringCellValue());
            assertEquals("3 despesas", total.getCell(1).getStringCellValue());
            assertTrue(negrito(wb, total.getCell(0)));
            assertTrue(negrito(wb, total.getCell(5)));
            assertMoeda("1420.00", total.getCell(5));

            Sheet porTipo = wb.getSheet("Por tipo");
            assertNotNull(porTipo, "segunda aba com os subtotais");
            assertTopo(wb, porTipo, "Despesas — Novembro/2026", 3, "Tipo", "Despesas", "Subtotal");
            assertEquals("Manutenção do campo", texto(porTipo, 4, 0));
            assertMoeda("1060.00", porTipo.getRow(4).getCell(2));
            Row totalTipo = porTipo.getRow(6);
            assertEquals("Total", totalTipo.getCell(0).getStringCellValue());
            assertMoeda("1420.00", totalTipo.getCell(2));
            assertTrue(negrito(wb, totalTipo.getCell(2)));
        }
    }

    @Test
    @DisplayName("Despesas filtradas por tipo: o tipo vai no título; lista vazia ainda tem o total zero")
    void despesasVaziaComTipo() throws Exception {
        RelatorioDespesasDTO r = new RelatorioDespesasDTO("ANO", 2026, null, "2026", TipoDespesa.UNIFORMES,
                "Uniformes", List.of(), List.of(), 0, new BigDecimal("0.00"));
        try (Workbook wb = abrir(service.despesas(r))) {
            Sheet s = wb.getSheet("Despesas");
            assertEquals("Despesas — 2026 — Uniformes", texto(s, 0, 0));
            assertEquals("Nenhuma despesa no período.", texto(s, 4, 0));
            assertEquals("0 despesas", texto(s, 5, 1));
            assertMoeda("0.00", s.getRow(5).getCell(5));
        }
    }

    // --- Inadimplentes ---

    @Test
    @DisplayName("Inadimplentes: título com o mês, meses abreviados, total devido numérico e linha de total")
    void inadimplentes() throws Exception {
        List<MesDevidoDTO> mesesAna = List.of(
                new MesDevidoDTO(2026, 10, "Out", new BigDecimal("50.00"), new BigDecimal("0.00"), new BigDecimal("50.00")),
                new MesDevidoDTO(2026, 11, "Nov", new BigDecimal("50.00"), new BigDecimal("0.00"), new BigDecimal("50.00")));
        List<MesDevidoDTO> mesesBia = List.of(
                new MesDevidoDTO(2026, 11, "Nov", new BigDecimal("50.00"), new BigDecimal("20.00"), new BigDecimal("30.00")));
        List<InadimplenteDTO> lista = new ArrayList<>();
        lista.add(new InadimplenteDTO(1, "Ana", "Ana Souza", "(19) 99999-8888", mesesAna, "Out, Nov", 2,
                new BigDecimal("100.00")));
        lista.add(new InadimplenteDTO(2, "Bia", "Beatriz", null, mesesBia, "Nov", 1, new BigDecimal("30.00")));
        RelatorioInadimplentesDTO r = new RelatorioInadimplentesDTO(2026, 11, "Novembro/2026", lista, 2,
                new BigDecimal("130.00"));

        try (Workbook wb = abrir(service.inadimplentes(r))) {
            Sheet s = wb.getSheet("Inadimplentes");
            assertTopo(wb, s, "Inadimplentes — até Novembro/2026", 3,
                    "Apelido", "Nome", "Telefone", "Meses em aberto", "Qtd. de meses", "Total devido");

            Row ana = s.getRow(4);
            assertEquals("Ana", ana.getCell(0).getStringCellValue());
            assertEquals("Ana Souza", ana.getCell(1).getStringCellValue());
            assertEquals("(19) 99999-8888", ana.getCell(2).getStringCellValue());
            assertEquals("Out, Nov", ana.getCell(3).getStringCellValue());
            assertEquals(CellType.NUMERIC, ana.getCell(4).getCellType());
            assertEquals(2, ana.getCell(4).getNumericCellValue());
            assertMoeda("100.00", ana.getCell(5));

            // Sem telefone: célula em branco
            Row bia = s.getRow(5);
            assertTrue(bia.getCell(2) == null || bia.getCell(2).getCellType() == CellType.BLANK);
            assertEquals("Nov", bia.getCell(3).getStringCellValue());

            Row total = s.getRow(6);
            assertEquals("Total", total.getCell(0).getStringCellValue());
            assertEquals("2 inadimplentes", total.getCell(1).getStringCellValue());
            assertEquals(3, total.getCell(4).getNumericCellValue());
            assertMoeda("130.00", total.getCell(5));
            assertTrue(negrito(wb, total.getCell(5)));
        }
    }

    // --- Caixa ---

    @Test
    @DisplayName("Caixa: saldo anterior, 12 meses, total do ano em negrito e saldos negativos como número")
    void caixa() throws Exception {
        List<MesCaixaDTO> meses = new ArrayList<>();
        String[] nomes = { "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho", "Agosto",
                "Setembro", "Outubro", "Novembro", "Dezembro" };
        BigDecimal acumulado = new BigDecimal("100.00");
        for (int m = 1; m <= 12; m++) {
            BigDecimal entradas = m == 1 ? new BigDecimal("500.00") : BigDecimal.ZERO.setScale(2);
            BigDecimal saidas = m == 1 ? new BigDecimal("650.00") : BigDecimal.ZERO.setScale(2);
            BigDecimal saldoMes = entradas.subtract(saidas);
            acumulado = acumulado.add(saldoMes);
            meses.add(new MesCaixaDTO(m, nomes[m - 1], entradas, saidas, saldoMes, acumulado));
        }
        ResumoCaixaDTO r = new ResumoCaixaDTO(2026, new BigDecimal("100.00"), meses, new BigDecimal("500.00"),
                new BigDecimal("650.00"), new BigDecimal("-150.00"), new BigDecimal("-50.00"));

        try (Workbook wb = abrir(service.caixa(r))) {
            Sheet s = wb.getSheet("Caixa 2026");
            assertNotNull(s);
            assertEquals("Saldo em 31/12/2025", texto(s, 3, 0));
            assertMoeda("100.00", s.getRow(3).getCell(1));
            assertTopo(wb, s, "Caixa — Resumo de 2026", 5,
                    "Mês", "Entradas", "Saídas", "Saldo do mês", "Saldo acumulado");

            Row jan = s.getRow(6);
            assertEquals("Janeiro", jan.getCell(0).getStringCellValue());
            assertMoeda("500.00", jan.getCell(1));
            assertMoeda("-150.00", jan.getCell(3));
            assertEquals("Dezembro", texto(s, 17, 0));

            Row total = s.getRow(18);
            assertEquals("Total 2026", total.getCell(0).getStringCellValue());
            assertTrue(negrito(wb, total.getCell(0)));
            assertMoeda("500.00", total.getCell(1));
            assertMoeda("650.00", total.getCell(2));
            assertMoeda("-150.00", total.getCell(3));
            assertMoeda("-50.00", total.getCell(4));
        }
    }
}
