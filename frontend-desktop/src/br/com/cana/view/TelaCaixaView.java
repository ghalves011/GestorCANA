package br.com.cana.view;

import br.com.cana.model.ResumoCaixa;
import br.com.cana.model.SaldoCaixa;
import br.com.cana.service.CaixaService;
import br.com.cana.service.DespesaService;
import br.com.cana.service.RelatorioService;
import br.com.cana.util.ImagemUtil;
import br.com.cana.util.MoedaUtil;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.time.Year;
import java.time.ZoneId;

/**
 * Caixa da associação (RF20, RF21, RF31).
 *
 * - No topo, o saldo em caixa acumulado desde o início (vermelho se negativo, verde se positivo).
 * - No meio, o resumo do ano escolhido: entradas pelo mês de referência da mensalidade (não pela
 *   data do pagamento), saídas pela data da despesa, saldo do mês e saldo acumulado, mais a
 *   linha de total do ano.
 * - Embaixo, "Exportar Excel" (o resumo do ano em .xlsx) e "Prestação de contas" (DialogPrestacaoContasView).
 *
 * Todas as contas são feitas na API (somas no banco); a tela só mostra.
 * Todas as rotas do caixa exigem a chave de acesso (ApiClient já envia).
 */
public class TelaCaixaView extends JFrame {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");

    static final Color COR_NEGATIVO = new Color(0xC6, 0x28, 0x28);
    static final Color COR_POSITIVO = new Color(0x1B, 0x7F, 0x3B);
    private static final Color COR_NEUTRO = new Color(0x33, 0x33, 0x33);
    private static final Font FONTE_SALDO = new Font("SansSerif", Font.BOLD, 28);

    private static final int COL_PRIMEIRO_VALOR = 1;

    private JLabel lblSaldo;
    private JLabel lblEntradasSaidas;
    private JLabel lblSaldoAnterior;
    private JSpinner spAno;
    private JTable tabela;
    private DefaultTableModel modelo;

    public TelaCaixaView() {
        setTitle("Gestor CANA - Caixa");
        ImagemUtil.configurarIcone(this);
        // 660 de altura: os 12 meses e a linha de total cabem sem rolar a tabela
        setSize(800, 660);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        setMinimumSize(new Dimension(760, 560)); // menor que isso, a tabela e os textos ficariam apertados
        setLayout(new BorderLayout());
        UIManager.put("Button.focus", new Color(0, 0, 0, 0));
        UIManager.put("Table.focusCellHighlightBorderColor", new Color(0, 0, 0, 0));
        UIManager.put("Table.focusSelectedCellHighlightBorderColor", new Color(0, 0, 0, 0));

        add(criarPainelSaldo(), BorderLayout.NORTH);
        add(criarPainelResumo(), BorderLayout.CENTER);
        add(criarRodape(), BorderLayout.SOUTH);

        // Fonte 12 em tudo (mesmo estilo das telas de despesas); só o saldo fica grande
        EstiloDespesa.aplicar(getContentPane());
        EstiloDespesa.estilizarTabela(tabela);
        lblSaldo.setFont(FONTE_SALDO);

        carregarSaldo();
        carregarResumo();
        spAno.addChangeListener(e -> carregarResumo());
    }

    // --- Montagem ---

    private JPanel criarPainelSaldo() {
        JPanel painel = new JPanel(new BorderLayout());
        painel.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));

        JPanel textos = new JPanel(new GridLayout(0, 1, 0, 4));
        JLabel titulo = new RotuloInteiro("Saldo em caixa");
        lblSaldo = new RotuloInteiro("—");
        lblEntradasSaidas = new RotuloInteiro(" ");
        textos.add(titulo);
        textos.add(lblSaldo);
        textos.add(lblEntradasSaidas);
        painel.add(textos, BorderLayout.WEST);

        JButton btnAtualizar = new BotaoInteiro("Atualizar");
        btnAtualizar.setToolTipText("Busca de novo o saldo e o resumo do ano");
        btnAtualizar.addActionListener(e -> {
            carregarSaldo();
            carregarResumo();
        });
        JPanel direita = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        direita.add(btnAtualizar);
        painel.add(direita, BorderLayout.EAST);
        return painel;
    }

    private JPanel criarPainelResumo() {
        JPanel painel = new JPanel(new BorderLayout());
        painel.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));

        JPanel filtros = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filtros.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        spAno = new JSpinner(new SpinnerNumberModel(Year.now(FUSO_BRASIL).getValue(), 2000, 2100, 1));
        spAno.setEditor(new JSpinner.NumberEditor(spAno, "#")); // sem o ponto de milhar (2.026)
        ((JSpinner.DefaultEditor) spAno.getEditor()).getTextField().setColumns(5);
        lblSaldoAnterior = new RotuloInteiro(" ");
        filtros.add(new RotuloInteiro("Ano:"));
        filtros.add(spAno);
        filtros.add(Box.createHorizontalStrut(16));
        filtros.add(lblSaldoAnterior);
        painel.add(filtros, BorderLayout.NORTH);

        modelo = new DefaultTableModel(
                new Object[] { "Mês", "Entradas", "Saídas", "Saldo do mês", "Saldo acumulado" }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tabela = new JTable(modelo);
        tabela.setFocusable(false);
        tabela.setRowSelectionAllowed(false);
        tabela.getTableHeader().setReorderingAllowed(false);
        tabela.setDefaultRenderer(Object.class, new RenderizadorCaixa());
        tabela.getColumnModel().getColumn(0).setPreferredWidth(140);
        for (int col = COL_PRIMEIRO_VALOR; col < modelo.getColumnCount(); col++) {
            tabela.getColumnModel().getColumn(col).setPreferredWidth(150);
        }
        painel.add(new JScrollPane(tabela), BorderLayout.CENTER);

        // Em duas linhas: numa só, encostava na borda e podia ser cortada em telas com escala maior
        JLabel legenda = new JLabel("<html>As entradas contam no mês de referência da mensalidade; "
                + "as saídas, pela data da despesa.<br>"
                + "Saldo acumulado: desde o início, até o fim de cada mês.</html>");
        legenda.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        painel.add(legenda, BorderLayout.SOUTH);
        return painel;
    }

    private JPanel criarRodape() {
        JPanel rodape = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rodape.setBorder(BorderFactory.createEmptyBorder(10, 10, 12, 10));
        JButton btnPrestacao = new BotaoInteiro("Prestação de contas");
        btnPrestacao.setToolTipText("Gera o texto do mês para o tesoureiro mandar no WhatsApp");
        btnPrestacao.addActionListener(e -> new DialogPrestacaoContasView(this).setVisible(true));

        // O resumo do ano escolhido em .xlsx (RF19), montado na API
        JButton btnExportar = new BotaoInteiro("Exportar Excel");
        btnExportar.setToolTipText("Salva o resumo do ano escolhido numa planilha do Excel (.xlsx)");
        btnExportar.addActionListener(e -> {
            int ano = ((Number) spAno.getValue()).intValue();
            ExportadorExcel.exportar(this, RelatorioService.urlExcelCaixa(ano), RelatorioService.nomeExcelCaixa(ano));
        });
        rodape.add(btnExportar);
        rodape.add(btnPrestacao);
        return rodape;
    }

    // --- Dados ---

    private void carregarSaldo() {
        try {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            SaldoCaixa s = CaixaService.saldo();
            lblSaldo.setText(moeda(s.getSaldo()));
            lblSaldo.setForeground(corDoValor(s.getSaldo()));
            lblSaldo.setToolTipText(s.isNegativo() ? "Saldo negativo: as despesas passaram das entradas" : null);
            lblEntradasSaidas.setText("Entradas " + moeda(s.getTotalEntradas())
                    + "   ·   Saídas " + moeda(s.getTotalSaidas()) + "   (desde o início)");
        } catch (Exception ex) {
            lblSaldo.setText("—");
            lblSaldo.setForeground(COR_NEUTRO);
            lblEntradasSaidas.setText(" ");
            erro("Erro ao carregar o saldo: " + DespesaService.mensagemDeErro(ex));
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    private void carregarResumo() {
        int ano = ((Number) spAno.getValue()).intValue();
        modelo.setRowCount(0);
        try {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            ResumoCaixa r = CaixaService.resumo(ano);
            lblSaldoAnterior.setText("Saldo em 31/12/" + (ano - 1) + ": " + moeda(r.getSaldoAnterior()));
            for (ResumoCaixa.Mes m : r.getMeses()) {
                modelo.addRow(new Object[] { m.getNomeMes(), m.getEntradas(), m.getSaidas(), m.getSaldoMes(),
                        m.getSaldoAcumulado() });
            }
            modelo.addRow(new Object[] { "Total " + ano, r.getTotalEntradas(), r.getTotalSaidas(), r.getSaldoAno(),
                    r.getSaldoFinal() });
        } catch (Exception ex) {
            lblSaldoAnterior.setText(" ");
            erro("Erro ao carregar o resumo de " + ano + ": " + DespesaService.mensagemDeErro(ex));
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    private void erro(String texto) {
        EstiloDespesa.mensagem(this, texto, "Caixa", JOptionPane.ERROR_MESSAGE);
    }

    // --- Formatação ---

    /** "R$ 1.234,56" ou "-R$ 50,00". */
    static String moeda(BigDecimal valor) {
        BigDecimal v = valor != null ? valor : BigDecimal.ZERO;
        return v.signum() < 0 ? "-" + MoedaUtil.formatar(v.negate()) : MoedaUtil.formatar(v);
    }

    static Color corDoValor(BigDecimal valor) {
        if (valor == null || valor.signum() == 0) {
            return COR_NEUTRO;
        }
        return valor.signum() < 0 ? COR_NEGATIVO : COR_POSITIVO;
    }

    // --- Botões e rótulos que nunca cortam o texto ---
    //
    // Com a escala de tela do Windows (125%, 150%...), o Swing mede o texto um pouco menor
    // do que ele sai desenhado, e o botão (ou rótulo) do tamanho exato cortava o fim com "...".
    // Estes componentes pedem a largura do texto medido + margens + uma folga, e nunca menos.

    /** Largura do texto na fonte atual, com as margens do componente e uma folga de ~12% (mín. 16 px). */
    static Dimension tamanhoComFolga(JComponent c, String texto, Dimension base) {
        if (texto == null || texto.isEmpty() || c.getFont() == null) {
            return base;
        }
        FontMetrics fm = c.getFontMetrics(c.getFont());
        Insets m = c.getInsets();
        int larguraTexto = fm.stringWidth(texto);
        int largura = larguraTexto + m.left + m.right + Math.max(16, larguraTexto / 8);
        return new Dimension(Math.max(base.width, largura), base.height);
    }

    /** JButton com a largura do texto inteiro (fonte 12, sem foco), mesmo com escala de tela. */
    static class BotaoInteiro extends JButton {
        BotaoInteiro(String texto) {
            super(texto);
            setFocusable(false);
        }

        @Override
        public Dimension getPreferredSize() {
            return tamanhoComFolga(this, getText(), super.getPreferredSize());
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }
    }

    /** JLabel com a largura do texto inteiro, mesmo com escala de tela. */
    static class RotuloInteiro extends JLabel {
        RotuloInteiro(String texto) {
            super(texto);
        }

        @Override
        public Dimension getPreferredSize() {
            return tamanhoComFolga(this, getText(), super.getPreferredSize());
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }
    }

    /**
     * Mês à esquerda e valores em R$ à direita, com a margem do EstiloDespesa.
     * Valores negativos em vermelho; a linha de total em negrito.
     */
    private static class RenderizadorCaixa extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                boolean hasFocus, int row, int column) {
            Object texto = value instanceof BigDecimal b ? moeda(b) : value;
            super.getTableCellRendererComponent(table, texto, false, false, row, column);
            setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
            setHorizontalAlignment(column >= COL_PRIMEIRO_VALOR ? SwingConstants.RIGHT : SwingConstants.LEFT);

            boolean total = row == table.getRowCount() - 1;
            setFont(total ? EstiloDespesa.FONTE_NEGRITO : EstiloDespesa.FONTE);
            setBackground(total ? new Color(0xEE, 0xEE, 0xEE) : table.getBackground());
            boolean negativo = value instanceof BigDecimal b && b.signum() < 0;
            setForeground(negativo ? COR_NEGATIVO : table.getForeground());
            return this;
        }
    }
}
