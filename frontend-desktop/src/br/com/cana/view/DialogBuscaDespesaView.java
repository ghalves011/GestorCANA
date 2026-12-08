package br.com.cana.view;

import br.com.cana.model.Despesa;
import br.com.cana.model.RelatorioDespesas;
import br.com.cana.model.TipoDespesa;
import br.com.cana.service.DespesaService;
import br.com.cana.service.RelatorioService;
import br.com.cana.util.DateUtil;
import br.com.cana.util.MoedaUtil;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pesquisa de despesas e relatório de despesas (RF17, RF18, RF19).
 *
 * Filtros: período (mês, ano inteiro ou geral), mês/ano (abre no mês atual) e tipo.
 * O período é o mês/ano civil da data da despesa (RN09). A API devolve em ordem cronológica
 * (a mesma do Excel); a tela mostra da mais recente para a mais antiga.
 * Abaixo da tabela, o total e o subtotal por tipo do que está filtrado, somados na API,
 * e o "Exportar Excel" (no painelRelatorios) com os mesmos filtros.
 * Duplo clique ou "Abrir para editar" devolve a despesa para o FormDespesaView.
 *
 * Os dados vêm de GET /relatorios/despesas, que exige a chave de acesso (como o cadastro).
 */
public class DialogBuscaDespesaView extends JDialog {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final String[] MESES = { "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho",
            "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro" };
    private static final String TODOS_OS_TIPOS = "Todos os tipos";

    private static final String PERIODO_MES = "Mês";
    private static final String PERIODO_ANO = "Ano inteiro";
    private static final String PERIODO_GERAL = "Geral (tudo)";

    // O subtotal mostra até 7 linhas sem rolar (são 7 tipos de despesa)
    private static final int LINHAS_SUBTOTAL = 7;
    private static final int LARGURA_SUBTOTAIS = 480;

    private JComboBox<String> cbPeriodo;
    private JComboBox<String> cbMes;
    private JSpinner spAno;
    private JComboBox<Object> cbTipo;
    private JTable tabela;
    private DefaultTableModel modelo;
    private JTable tabelaSubtotais;
    private DefaultTableModel modeloSubtotais;
    private JScrollPane scrollSubtotais;
    private JLabel lblTotal;
    private JButton btnExportar;

    private List<Despesa> listaFiltrada = new ArrayList<>();
    private Integer idSelecionado;

    public DialogBuscaDespesaView(Frame parent, List<TipoDespesa> tipos) {
        super(parent, "Pesquisa de Despesas", true);
        // 6 colunas com valores em R$ que não podem ser cortados, mais o subtotal por tipo embaixo
        setSize(920, 720);
        setMinimumSize(new Dimension(860, 600));
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout());
        UIManager.put("Button.focus", new Color(0, 0, 0, 0));
        UIManager.put("Table.focusCellHighlightBorderColor", new Color(0, 0, 0, 0));
        UIManager.put("Table.focusSelectedCellHighlightBorderColor", new Color(0, 0, 0, 0));

        add(criarPainelFiltros(tipos), BorderLayout.NORTH);
        add(criarTabela(), BorderLayout.CENTER);
        add(criarRodape(), BorderLayout.SOUTH);

        // Fonte 12 em tudo; tabelas com linhas de 24 px e cabeçalho em negrito; total em negrito
        EstiloDespesa.aplicar(getContentPane());
        EstiloDespesa.estilizarTabela(tabela);
        EstiloDespesa.estilizarTabela(tabelaSubtotais);
        lblTotal.setFont(EstiloDespesa.FONTE_NEGRITO);
        ajustarAlturaSubtotais();

        // Carrega o mês atual e só depois liga os eventos dos filtros
        carregarDespesas();
        cbPeriodo.addActionListener(e -> {
            habilitarFiltrosDoPeriodo();
            carregarDespesas();
        });
        cbMes.addActionListener(e -> carregarDespesas());
        spAno.addChangeListener(e -> carregarDespesas());
        cbTipo.addActionListener(e -> carregarDespesas());
    }

    private JPanel criarPainelFiltros(List<TipoDespesa> tipos) {
        JPanel painel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        painel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        YearMonth atual = YearMonth.now(FUSO_BRASIL);

        cbPeriodo = new JComboBox<>(new String[] { PERIODO_MES, PERIODO_ANO, PERIODO_GERAL });
        cbPeriodo.setFocusable(false);

        cbMes = new JComboBox<>(MESES);
        cbMes.setFocusable(false);
        cbMes.setSelectedIndex(atual.getMonthValue() - 1);

        spAno = new JSpinner(new SpinnerNumberModel(atual.getYear(), 2000, 2100, 1));
        spAno.setEditor(new JSpinner.NumberEditor(spAno, "#")); // sem o ponto de milhar (2.026)
        ((JSpinner.DefaultEditor) spAno.getEditor()).getTextField().setColumns(5); // o ano não fica apertado

        cbTipo = new JComboBox<>();
        cbTipo.setFocusable(false);
        cbTipo.addItem(TODOS_OS_TIPOS);
        if (tipos != null) {
            for (TipoDespesa t : tipos) {
                cbTipo.addItem(t);
            }
        }

        painel.add(new TelaCaixaView.RotuloInteiro("Período:"));
        painel.add(cbPeriodo);
        painel.add(Box.createHorizontalStrut(8));
        painel.add(new TelaCaixaView.RotuloInteiro("Mês:"));
        painel.add(cbMes);
        painel.add(Box.createHorizontalStrut(8));
        painel.add(new TelaCaixaView.RotuloInteiro("Ano:"));
        painel.add(spAno);
        painel.add(Box.createHorizontalStrut(8));
        painel.add(new TelaCaixaView.RotuloInteiro("Tipo:"));
        painel.add(cbTipo);
        return painel;
    }

    /** O mês só vale no período "Mês"; o ano vale no "Mês" e no "Ano inteiro". */
    private void habilitarFiltrosDoPeriodo() {
        Object periodo = cbPeriodo.getSelectedItem();
        cbMes.setEnabled(PERIODO_MES.equals(periodo));
        spAno.setEnabled(!PERIODO_GERAL.equals(periodo));
    }

    private JScrollPane criarTabela() {
        modelo = new DefaultTableModel(new Object[] { "Data", "Nome", "Tipo", "Qtd", "Valor unitário", "Total" }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tabela = new JTable(modelo);
        tabela.setFocusable(false);
        tabela.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabela.getTableHeader().setReorderingAllowed(false);

        // Texto à esquerda e números à direita, com margem para não encostar na grade
        tabela.setDefaultRenderer(Object.class, EstiloDespesa.celula(SwingConstants.LEFT));
        DefaultTableCellRenderer direita = EstiloDespesa.celula(SwingConstants.RIGHT);
        for (int col = 3; col <= 5; col++) {
            tabela.getColumnModel().getColumn(col).setCellRenderer(direita);
        }

        // Larguras pensadas para a fonte 12, com folga para "R$ 99.999.999,99"
        fixarLargura(tabela, 0, 100);  // Data
        tabela.getColumnModel().getColumn(1).setPreferredWidth(280); // Nome
        tabela.getColumnModel().getColumn(2).setPreferredWidth(170); // Tipo
        fixarLargura(tabela, 3, 70);   // Qtd
        fixarLargura(tabela, 4, 140);  // Valor unitário
        fixarLargura(tabela, 5, 140);  // Total

        // Duplo clique abre a despesa para editar
        tabela.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                if (evt.getClickCount() == 2) {
                    acaoSelecionar();
                }
            }
        });
        return new JScrollPane(tabela);
    }

    private JPanel criarRodape() {
        JPanel rodape = new JPanel(new BorderLayout(0, 8));
        rodape.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));

        // Total do que está filtrado, logo abaixo da tabela
        lblTotal = new TelaCaixaView.RotuloInteiro(" ");
        rodape.add(lblTotal, BorderLayout.NORTH);

        // Subtotal por tipo (RF18), do maior para o menor
        modeloSubtotais = new DefaultTableModel(new Object[] { "Subtotal por tipo", "Despesas", "Subtotal" }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tabelaSubtotais = new JTable(modeloSubtotais);
        tabelaSubtotais.setFocusable(false);
        tabelaSubtotais.setRowSelectionAllowed(false);
        tabelaSubtotais.getTableHeader().setReorderingAllowed(false);
        tabelaSubtotais.setDefaultRenderer(Object.class, EstiloDespesa.celula(SwingConstants.LEFT));
        DefaultTableCellRenderer direita = EstiloDespesa.celula(SwingConstants.RIGHT);
        tabelaSubtotais.getColumnModel().getColumn(1).setCellRenderer(direita);
        tabelaSubtotais.getColumnModel().getColumn(2).setCellRenderer(direita);
        tabelaSubtotais.getColumnModel().getColumn(0).setPreferredWidth(LARGURA_SUBTOTAIS - 230);
        fixarLargura(tabelaSubtotais, 1, 90);
        fixarLargura(tabelaSubtotais, 2, 140);
        scrollSubtotais = new JScrollPane(tabelaSubtotais);

        // À esquerda, com largura própria: o subtotal é curto e não precisa da linha inteira
        JPanel painelSubtotais = new JPanel(new BorderLayout());
        painelSubtotais.add(scrollSubtotais, BorderLayout.WEST);
        rodape.add(painelSubtotais, BorderLayout.CENTER);

        JPanel barraAcoes = new JPanel(new BorderLayout());

        // Relatórios (RF19): a exportação usa os mesmos filtros da tela
        JPanel painelRelatorios = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        btnExportar = new TelaCaixaView.BotaoInteiro("Exportar Excel");
        btnExportar.setToolTipText("Salva a lista e o subtotal por tipo numa planilha do Excel (.xlsx)");
        btnExportar.addActionListener(e -> exportar());
        painelRelatorios.add(btnExportar);
        barraAcoes.add(painelRelatorios, BorderLayout.WEST);

        JButton btnSelecionar = new TelaCaixaView.BotaoInteiro("Abrir para editar");
        btnSelecionar.addActionListener(e -> acaoSelecionar());
        barraAcoes.add(btnSelecionar, BorderLayout.EAST);

        rodape.add(barraAcoes, BorderLayout.SOUTH);
        return rodape;
    }

    /** Altura do cabeçalho mais as 7 linhas do subtotal, já com a fonte e a altura de linha finais. */
    private void ajustarAlturaSubtotais() {
        Insets bordas = scrollSubtotais.getInsets();
        int altura = tabelaSubtotais.getTableHeader().getPreferredSize().height
                + LINHAS_SUBTOTAL * tabelaSubtotais.getRowHeight() + bordas.top + bordas.bottom + 2;
        scrollSubtotais.setPreferredSize(new Dimension(LARGURA_SUBTOTAIS, altura));
    }

    private static void fixarLargura(JTable t, int coluna, int largura) {
        t.getColumnModel().getColumn(coluna).setPreferredWidth(largura);
        t.getColumnModel().getColumn(coluna).setMinWidth(largura);
        t.getColumnModel().getColumn(coluna).setMaxWidth(largura);
    }

    // --- Filtros escolhidos ---

    /** Ano do filtro, ou null no período "Geral". */
    private Integer anoFiltro() {
        return PERIODO_GERAL.equals(cbPeriodo.getSelectedItem()) ? null : ((Number) spAno.getValue()).intValue();
    }

    /** Mês do filtro (1 a 12), ou null nos períodos "Ano inteiro" e "Geral". */
    private Integer mesFiltro() {
        return PERIODO_MES.equals(cbPeriodo.getSelectedItem()) ? cbMes.getSelectedIndex() + 1 : null;
    }

    /** Valor do tipo escolhido (ex.: MANUTENCAO_CAMPO), ou null para todos. */
    private String tipoFiltro() {
        return cbTipo.getSelectedItem() instanceof TipoDespesa t ? t.getValor() : null;
    }

    // --- Dados ---

    /** Lista, subtotais e total vêm juntos da API, com os filtros da tela (inclusive o tipo). */
    private void carregarDespesas() {
        RelatorioDespesas r = null;
        try {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            r = RelatorioService.despesas(anoFiltro(), mesFiltro(), tipoFiltro());
        } catch (Exception ex) {
            EstiloDespesa.mensagem(this, "Erro ao carregar as despesas da API: "
                    + DespesaService.mensagemDeErro(ex), "Erro de Conexão", JOptionPane.ERROR_MESSAGE);
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
        mostrar(r);
    }

    private void mostrar(RelatorioDespesas r) {
        modelo.setRowCount(0);
        modeloSubtotais.setRowCount(0);
        // Na tela, da mais recente para a mais antiga (a API e o Excel ficam em ordem cronológica)
        listaFiltrada = r != null ? new ArrayList<>(r.getDespesas()) : new ArrayList<>();
        Collections.reverse(listaFiltrada);
        btnExportar.setEnabled(r != null);

        for (Despesa d : listaFiltrada) {
            modelo.addRow(new Object[] {
                    DateUtil.paraUsuario(d.getData()),
                    d.getNome(),
                    d.getTipoRotulo(),
                    d.getQuantidade(),
                    MoedaUtil.formatar(d.getValorUnitario()),
                    MoedaUtil.formatar(d.getTotal())
            });
        }
        if (r == null) {
            lblTotal.setText(" ");
            return;
        }
        for (RelatorioDespesas.Subtotal s : r.getSubtotais()) {
            modeloSubtotais.addRow(new Object[] { s.getTipoRotulo(), s.getQuantidade(),
                    MoedaUtil.formatar(s.getTotal()) });
        }

        long n = r.getQuantidade();
        String qtd = n == 0 ? "Nenhuma despesa" : n == 1 ? "1 despesa" : n + " despesas";
        String periodo = r.getDescricao() + (r.getTipoRotulo() != null ? " — " + r.getTipoRotulo() : "");
        lblTotal.setText("Total (" + periodo + "): " + MoedaUtil.formatar(r.getTotal()) + "   (" + qtd + ")");
    }

    private void exportar() {
        Integer ano = anoFiltro();
        Integer mes = mesFiltro();
        ExportadorExcel.exportar(this, RelatorioService.urlExcelDespesas(ano, mes, tipoFiltro()),
                RelatorioService.nomeExcelDespesas(ano, mes));
    }

    private void acaoSelecionar() {
        int linha = tabela.getSelectedRow();
        if (linha != -1) {
            this.idSelecionado = listaFiltrada.get(tabela.convertRowIndexToModel(linha)).getId();
            this.dispose(); // Fecha e volta para o formulário
        } else {
            EstiloDespesa.mensagem(this, "Selecione uma despesa na tabela.");
        }
    }

    /** Id da despesa escolhida, ou null se o diálogo foi fechado sem escolher. */
    public Integer getIdSelecionado() {
        return idSelecionado;
    }
}
