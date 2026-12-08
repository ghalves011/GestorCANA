package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.DespesaDTO;
import br.com.cana.gestorcana_api.dto.InadimplenteDTO;
import br.com.cana.gestorcana_api.dto.MesCaixaDTO;
import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO;
import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO.SubtotalTipoDespesaDTO;
import br.com.cana.gestorcana_api.dto.RelatorioInadimplentesDTO;
import br.com.cana.gestorcana_api.dto.ResumoCaixaDTO;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Exportação dos relatórios para Excel (.xlsx), com o Apache POI (RF19).
 *
 * Toda planilha segue o mesmo formato:
 *  - linha 1: título (ex.: "Inadimplentes — até Novembro/2026");
 *  - linha 2: data e hora da geração (São Paulo);
 *  - cabeçalho em negrito, congelado (fica visível ao rolar);
 *  - datas como data (dd/mm/aaaa) e valores como NÚMERO com o formato R$ #,##0.00,
 *    para o tesoureiro poder somar no Excel;
 *  - linha de total em negrito (o total vem pronto do banco, RNF02);
 *  - largura das colunas ajustada pelo conteúdo.
 *
 * A largura é calculada pelo tamanho do texto, sem o autoSizeColumn: ele depende das
 * fontes instaladas no sistema, e o container da API não tem nenhuma.
 */
@Service
public class ExportacaoExcelService {

    public static final String CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    static final String FORMATO_MOEDA = "\"R$ \"#,##0.00;-\"R$ \"#,##0.00";
    static final String FORMATO_DATA = "dd/mm/yyyy";

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter FORMATO_GERADO_EM = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    private final Clock relogio;

    @Autowired
    public ExportacaoExcelService() {
        this(Clock.system(FUSO_BRASIL));
    }

    // Usado nos testes para fixar a data de geração.
    ExportacaoExcelService(Clock relogio) {
        this.relogio = relogio;
    }

    /** "Gerado em 08/12/2026 às 14:30", no horário de Brasília. */
    String geradoEm() {
        return "Gerado em " + LocalDateTime.ofInstant(relogio.instant(), FUSO_BRASIL).format(FORMATO_GERADO_EM);
    }

    // --- Relatório de despesas: aba "Despesas" e aba "Por tipo" ---

    public static String tituloDespesas(RelatorioDespesasDTO r) {
        String titulo = "Despesas — " + r.descricao();
        return r.tipoRotulo() != null ? titulo + " — " + r.tipoRotulo() : titulo;
    }

    public byte[] despesas(RelatorioDespesasDTO r) {
        try (Planilha p = new Planilha()) {
            String titulo = tituloDespesas(r);

            Aba lista = p.aba("Despesas", titulo, geradoEm());
            lista.cabecalho("Data", "Nome", "Tipo", "Qtd", "Valor unitário", "Total");
            for (DespesaDTO d : r.despesas()) {
                lista.linha(d.data(), d.nome(), d.tipoRotulo(), d.quantidade(), d.valorUnitario(), d.total());
            }
            if (r.despesas().isEmpty()) {
                lista.nota("Nenhuma despesa no período.");
            }
            lista.total("Total", plural(r.quantidade(), "despesa", "despesas"), null, null, null, r.total());
            lista.ajustarLarguras();

            Aba porTipo = p.aba("Por tipo", titulo, geradoEm());
            porTipo.cabecalho("Tipo", "Despesas", "Subtotal");
            for (SubtotalTipoDespesaDTO s : r.subtotais()) {
                porTipo.linha(s.tipoRotulo(), s.quantidade(), s.total());
            }
            porTipo.total("Total", r.quantidade(), r.total());
            porTipo.ajustarLarguras();

            return p.bytes();
        }
    }

    // --- Inadimplentes ---

    public static String tituloInadimplentes(RelatorioInadimplentesDTO r) {
        return "Inadimplentes — até " + r.referencia();
    }

    public byte[] inadimplentes(RelatorioInadimplentesDTO r) {
        try (Planilha p = new Planilha()) {
            Aba aba = p.aba("Inadimplentes", tituloInadimplentes(r), geradoEm());
            aba.cabecalho("Apelido", "Nome", "Telefone", "Meses em aberto", "Qtd. de meses", "Total devido");
            long totalMeses = 0;
            for (InadimplenteDTO i : r.inadimplentes()) {
                // Telefone vazio fica com a célula em branco (null não é escrito)
                aba.linha(i.apelido(), i.nome(), i.telefone(), i.mesesAbreviados(), i.quantidadeMeses(),
                        i.totalDevido());
                totalMeses += i.quantidadeMeses();
            }
            if (r.inadimplentes().isEmpty()) {
                aba.nota("Nenhum inadimplente.");
            }
            aba.total("Total", plural(r.quantidadeInadimplentes(), "inadimplente", "inadimplentes"), null, null,
                    totalMeses, r.totalDevido());
            aba.ajustarLarguras();
            return p.bytes();
        }
    }

    // --- Resumo do Caixa do ano ---

    public static String tituloCaixa(ResumoCaixaDTO r) {
        return "Caixa — Resumo de " + r.ano();
    }

    public byte[] caixa(ResumoCaixaDTO r) {
        try (Planilha p = new Planilha()) {
            Aba aba = p.aba("Caixa " + r.ano(), tituloCaixa(r), geradoEm());
            aba.linha("Saldo em 31/12/" + (r.ano() - 1), r.saldoAnterior());
            aba.linhaVazia();
            aba.cabecalho("Mês", "Entradas", "Saídas", "Saldo do mês", "Saldo acumulado");
            for (MesCaixaDTO m : r.meses()) {
                aba.linha(m.nomeMes(), m.entradas(), m.saidas(), m.saldoMes(), m.saldoAcumulado());
            }
            aba.total("Total " + r.ano(), r.totalEntradas(), r.totalSaidas(), r.saldoAno(), r.saldoFinal());
            aba.linhaVazia();
            aba.nota("As entradas contam no mês de referência da mensalidade; as saídas, pela data da despesa. "
                    + "Saldo acumulado: desde o início, até o fim de cada mês.");
            aba.ajustarLarguras();
            return p.bytes();
        }
    }

    private static String plural(long n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }

    // --- Montagem da planilha ---

    /** Uma pasta de trabalho com os estilos comuns. */
    private static final class Planilha implements AutoCloseable {

        private final XSSFWorkbook wb = new XSSFWorkbook();
        final CellStyle titulo;
        final CellStyle subtitulo;
        final CellStyle cabecalho;
        final CellStyle texto;
        final CellStyle data;
        final CellStyle inteiro;
        final CellStyle moeda;
        final CellStyle totalTexto;
        final CellStyle totalInteiro;
        final CellStyle totalMoeda;

        Planilha() {
            Font fonteTitulo = wb.createFont();
            fonteTitulo.setBold(true);
            fonteTitulo.setFontHeightInPoints((short) 14);
            Font fonteNegrito = wb.createFont();
            fonteNegrito.setBold(true);
            Font fonteCinza = wb.createFont();
            fonteCinza.setItalic(true);
            fonteCinza.setColor(IndexedColors.GREY_50_PERCENT.getIndex());

            short formatoMoeda = wb.createDataFormat().getFormat(FORMATO_MOEDA);
            short formatoData = wb.createDataFormat().getFormat(FORMATO_DATA);
            short formatoInteiro = wb.createDataFormat().getFormat("0");

            titulo = wb.createCellStyle();
            titulo.setFont(fonteTitulo);
            subtitulo = wb.createCellStyle();
            subtitulo.setFont(fonteCinza);

            cabecalho = wb.createCellStyle();
            cabecalho.setFont(fonteNegrito);
            cabecalho.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            cabecalho.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            cabecalho.setBorderBottom(BorderStyle.THIN);

            texto = wb.createCellStyle();
            data = wb.createCellStyle();
            data.setDataFormat(formatoData);
            inteiro = wb.createCellStyle();
            inteiro.setDataFormat(formatoInteiro);
            moeda = wb.createCellStyle();
            moeda.setDataFormat(formatoMoeda);

            totalTexto = estiloTotal(fonteNegrito);
            totalInteiro = estiloTotal(fonteNegrito);
            totalInteiro.setDataFormat(formatoInteiro);
            totalMoeda = estiloTotal(fonteNegrito);
            totalMoeda.setDataFormat(formatoMoeda);
        }

        private CellStyle estiloTotal(Font negrito) {
            CellStyle s = wb.createCellStyle();
            s.setFont(negrito);
            s.setBorderTop(BorderStyle.THIN);
            return s;
        }

        /** Nova aba já com o título e a linha "Gerado em ...". */
        Aba aba(String nome, String tituloAba, String geradoEm) {
            Aba aba = new Aba(this, wb.createSheet(nome));
            aba.textoSolto(tituloAba, titulo);
            aba.textoSolto(geradoEm, subtitulo);
            aba.linhaVazia();
            return aba;
        }

        byte[] bytes() {
            try (ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
                wb.write(saida);
                return saida.toByteArray();
            } catch (IOException e) {
                throw new UncheckedIOException("Falha ao gerar a planilha.", e);
            }
        }

        @Override
        public void close() {
            try {
                wb.close();
            } catch (IOException ignorada) {
                // pasta em memória: nada a liberar
            }
        }
    }

    /** Uma aba: escreve linha a linha e guarda a largura de cada coluna. */
    private static final class Aba {

        private static final int LARGURA_MINIMA = 8;
        private static final int LARGURA_MAXIMA = 60;

        private final Planilha p;
        private final Sheet sheet;
        private final List<Integer> larguras = new ArrayList<>();
        private int proxima = 0;

        Aba(Planilha p, Sheet sheet) {
            this.p = p;
            this.sheet = sheet;
        }

        /** Texto na coluna A que não conta para a largura (título, data de geração, nota). */
        void textoSolto(String valor, CellStyle estilo) {
            Cell c = sheet.createRow(proxima++).createCell(0);
            c.setCellValue(valor);
            c.setCellStyle(estilo);
        }

        void nota(String valor) {
            textoSolto(valor, p.subtitulo);
        }

        void linhaVazia() {
            proxima++;
        }

        /** Cabeçalho em negrito e congelado: as linhas acima dele e ele mesmo ficam sempre visíveis. */
        void cabecalho(String... titulos) {
            Row row = sheet.createRow(proxima++);
            for (int i = 0; i < titulos.length; i++) {
                Cell c = row.createCell(i);
                c.setCellValue(titulos[i]);
                c.setCellStyle(p.cabecalho);
                medir(i, titulos[i].length() + 2);
            }
            sheet.createFreezePane(0, proxima);
        }

        void linha(Object... valores) {
            escrever(false, valores);
        }

        void total(Object... valores) {
            escrever(true, valores);
        }

        private void escrever(boolean total, Object... valores) {
            Row row = sheet.createRow(proxima++);
            for (int i = 0; i < valores.length; i++) {
                Object v = valores[i];
                if (v == null) {
                    continue;
                }
                Cell c = row.createCell(i);
                if (v instanceof BigDecimal b) {
                    // Número de verdade (não texto): o Excel consegue somar
                    c.setCellValue(b.doubleValue());
                    c.setCellStyle(total ? p.totalMoeda : p.moeda);
                    medir(i, b.abs().toBigInteger().toString().length() * 4 / 3 + 8);
                } else if (v instanceof Number n) {
                    c.setCellValue(n.doubleValue());
                    c.setCellStyle(total ? p.totalInteiro : p.inteiro);
                    medir(i, n.toString().length() + 2);
                } else if (v instanceof LocalDate d) {
                    c.setCellValue(d);
                    c.setCellStyle(p.data);
                    medir(i, 12);
                } else {
                    String s = v.toString();
                    c.setCellValue(s);
                    c.setCellStyle(total ? p.totalTexto : p.texto);
                    medir(i, s.length() + 2);
                }
            }
        }

        private void medir(int coluna, int caracteres) {
            while (larguras.size() <= coluna) {
                larguras.add(LARGURA_MINIMA);
            }
            larguras.set(coluna, Math.max(larguras.get(coluna), Math.min(caracteres, LARGURA_MAXIMA)));
        }

        /** Largura em 1/256 de caractere, com 10% de folga para o negrito. */
        void ajustarLarguras() {
            for (int i = 0; i < larguras.size(); i++) {
                sheet.setColumnWidth(i, (int) Math.ceil(larguras.get(i) * 1.1) * 256);
            }
        }
    }
}
