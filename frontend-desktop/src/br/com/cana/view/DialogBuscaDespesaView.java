package br.com.cana.view;

import br.com.cana.model.Despesa;
import br.com.cana.model.TipoDespesa;
import br.com.cana.service.DespesaService;
import br.com.cana.util.DateUtil;
import br.com.cana.util.MoedaUtil;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Pesquisa de despesas (mesmo padrão do DialogBuscaView de jogadores).
 *
 * Filtros: mês/ano (abre no mês atual) e tipo. Abaixo da tabela, o total do que está filtrado.
 * Duplo clique ou "Abrir para editar" devolve a despesa para o FormDespesaView.
 *
 * Preparada para os relatórios de despesas (RF17-RF19: mensal, anual, por tipo e exportação),
 * que entram num próximo cartão: os botões vão no painel "painelRelatorios" do rodapé e podem
 * reaproveitar os filtros (getPeriodo / tipo selecionado) e a lista filtrada desta tela.
 */
public class DialogBuscaDespesaView extends JDialog {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final String[] MESES = { "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho",
            "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro" };
    private static final String TODOS_OS_TIPOS = "Todos os tipos";

    private JComboBox<String> cbMes;
    private JSpinner spAno;
    private JComboBox<Object> cbTipo;
    private JTable tabela;
    private DefaultTableModel modelo;
    private JLabel lblTotal;

    private List<Despesa> despesasDoPeriodo = new ArrayList<>();
    private List<Despesa> listaFiltrada = new ArrayList<>();
    private Integer idSelecionado;

    public DialogBuscaDespesaView(Frame parent, List<TipoDespesa> tipos) {
        super(parent, "Pesquisa de Despesas", true);
        // Um pouco maior que o de jogadores: 6 colunas, com valores em R$ que não podem ser cortados
        setSize(900, 620);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout());
        UIManager.put("Button.focus", new Color(0, 0, 0, 0));
        UIManager.put("Table.focusCellHighlightBorderColor", new Color(0, 0, 0, 0));
        UIManager.put("Table.focusSelectedCellHighlightBorderColor", new Color(0, 0, 0, 0));

        add(criarPainelFiltros(tipos), BorderLayout.NORTH);
        add(criarTabela(), BorderLayout.CENTER);
        add(criarRodape(), BorderLayout.SOUTH);

        // Fonte 12 em tudo; tabela com linhas de 24 px e cabeçalho em negrito; total em negrito
        EstiloDespesa.aplicar(getContentPane());
        EstiloDespesa.estilizarTabela(tabela);
        lblTotal.setFont(EstiloDespesa.FONTE_NEGRITO);

        // Carrega o mês atual e só depois liga os eventos dos filtros
        carregarDespesas();
        cbMes.addActionListener(e -> carregarDespesas());
        spAno.addChangeListener(e -> carregarDespesas());
        cbTipo.addActionListener(e -> filtrar());
    }

    private JPanel criarPainelFiltros(List<TipoDespesa> tipos) {
        JPanel painel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        painel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        YearMonth atual = YearMonth.now(FUSO_BRASIL);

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

        painel.add(new JLabel("Mês:"));
        painel.add(cbMes);
        painel.add(Box.createHorizontalStrut(8));
        painel.add(new JLabel("Ano:"));
        painel.add(spAno);
        painel.add(Box.createHorizontalStrut(8));
        painel.add(new JLabel("Tipo:"));
        painel.add(cbTipo);
        return painel;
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
        fixarLargura(0, 100);  // Data
        tabela.getColumnModel().getColumn(1).setPreferredWidth(280); // Nome
        tabela.getColumnModel().getColumn(2).setPreferredWidth(170); // Tipo
        fixarLargura(3, 70);   // Qtd
        fixarLargura(4, 140);  // Valor unitário
        fixarLargura(5, 140);  // Total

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
        JPanel rodape = new JPanel(new BorderLayout());
        rodape.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));

        // Total do que está filtrado, logo abaixo da tabela
        lblTotal = new JLabel();
        rodape.add(lblTotal, BorderLayout.NORTH);

        JPanel barraAcoes = new JPanel(new BorderLayout());
        barraAcoes.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));

        // Espaço reservado para os relatórios (RF17-RF19), próximo cartão
        JPanel painelRelatorios = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        barraAcoes.add(painelRelatorios, BorderLayout.WEST);

        JButton btnSelecionar = new JButton("Abrir para editar");
        btnSelecionar.setFocusable(false);
        btnSelecionar.addActionListener(e -> acaoSelecionar());
        barraAcoes.add(btnSelecionar, BorderLayout.EAST);

        rodape.add(barraAcoes, BorderLayout.SOUTH);
        return rodape;
    }

    private void fixarLargura(int coluna, int largura) {
        tabela.getColumnModel().getColumn(coluna).setPreferredWidth(largura);
        tabela.getColumnModel().getColumn(coluna).setMinWidth(largura);
        tabela.getColumnModel().getColumn(coluna).setMaxWidth(largura);
    }

    /** Primeiro e último dia do mês/ano escolhidos. */
    private LocalDate[] getPeriodo() {
        YearMonth ym = YearMonth.of(((Number) spAno.getValue()).intValue(), cbMes.getSelectedIndex() + 1);
        return new LocalDate[] { ym.atDay(1), ym.atEndOfMonth() };
    }

    private void carregarDespesas() {
        LocalDate[] periodo = getPeriodo();
        try {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            despesasDoPeriodo = DespesaService.listar(periodo[0], periodo[1]);
        } catch (Exception ex) {
            despesasDoPeriodo = new ArrayList<>();
            EstiloDespesa.mensagem(this, "Erro ao carregar as despesas da API: "
                    + DespesaService.mensagemDeErro(ex), "Erro de Conexão", JOptionPane.ERROR_MESSAGE);
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
        filtrar();
    }

    /** O filtro de tipo é aplicado aqui, sobre as despesas do mês já carregadas. */
    private void filtrar() {
        Object tipo = cbTipo.getSelectedItem();
        if (tipo instanceof TipoDespesa t) {
            listaFiltrada = despesasDoPeriodo.stream()
                    .filter(d -> t.getValor().equals(d.getTipo()))
                    .collect(Collectors.toList());
        } else {
            listaFiltrada = new ArrayList<>(despesasDoPeriodo);
        }
        atualizarTabela();
    }

    private void atualizarTabela() {
        modelo.setRowCount(0);
        BigDecimal soma = BigDecimal.ZERO;
        for (Despesa d : listaFiltrada) {
            modelo.addRow(new Object[] {
                    DateUtil.paraUsuario(d.getData()),
                    d.getNome(),
                    d.getTipoRotulo(),
                    d.getQuantidade(),
                    MoedaUtil.formatar(d.getValorUnitario()),
                    MoedaUtil.formatar(d.getTotal())
            });
            if (d.getTotal() != null) {
                soma = soma.add(d.getTotal());
            }
        }
        int n = listaFiltrada.size();
        String qtd = n == 0 ? "Nenhuma despesa" : n == 1 ? "1 despesa" : n + " despesas";
        lblTotal.setText("Total do filtro: " + MoedaUtil.formatar(soma) + "   (" + qtd + ")");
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
