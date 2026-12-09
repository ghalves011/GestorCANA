package br.com.cana.view;

import br.com.cana.model.RelatorioInadimplentes;
import br.com.cana.service.DespesaService;
import br.com.cana.service.RelatorioService;
import br.com.cana.util.MoedaUtil;
import br.com.cana.util.WhatsAppUtil;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.YearMonth;

/**
 * Relatório de inadimplentes: quem deve, quais meses e quanto (aberto pelo botão
 * "Inadimplentes" da tela de Contribuições).
 *
 * - Filtros: o ano e "até o mês". Abre no último mês já vencido: a mensalidade vence no dia 10
 *   (RN18), então no dia 08/12 é novembro e no dia 11/12 já é dezembro. Só aparecem meses vencidos.
 * - Conta só o mês PENDENTE com valor a pagar; D.M e desconto de 100% não contam. Goleiros,
 *   avulsos e inativos ficam de fora, assim como os meses anteriores à admissão do jogador.
 *   Tudo isso é decidido na API; a tela só mostra.
 * - Busca os dados sempre que abre; "Atualizar" busca de novo (um pagamento ou estorno feito
 *   em outro computador ou no celular com esta janela aberta só aparece assim).
 * - Do maior para o menor total devido; no empate, pelo apelido.
 * - Clicar no telefone abre a conversa do jogador no WhatsApp (WhatsAppUtil, sem texto).
 * - "Exportar Excel" baixa a mesma lista em .xlsx.
 */
public class DialogInadimplentesView extends JDialog {

    private static final int COL_TELEFONE = 2;
    private static final Color COR_LINK = new Color(0x1565C0);

    private static final String[] MESES = { "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho",
            "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro" };

    private final YearMonth ultimoVencido = RelatorioService.ultimoMesVencido();

    private JSpinner spAno;
    private JComboBox<String> cbMes;
    private JTable tabela;
    private DefaultTableModel modelo;
    private JLabel lblTotal;
    private JButton btnAtualizar;
    private JButton btnExportar;

    // Evita recarregar enquanto o combo de meses é remontado
    private boolean montandoMeses;

    public DialogInadimplentesView(Frame parent) {
        super(parent, "Inadimplentes", true);
        // Largo o bastante para "Jan, Fev, ..., Dez" (12 meses) e o telefone caberem inteiros
        setSize(1180, 620);
        setMinimumSize(new Dimension(1040, 440));
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout());
        UIManager.put("Table.focusCellHighlightBorderColor", new Color(0, 0, 0, 0));
        UIManager.put("Table.focusSelectedCellHighlightBorderColor", new Color(0, 0, 0, 0));

        add(criarFiltros(), BorderLayout.NORTH);
        add(criarTabela(), BorderLayout.CENTER);
        add(criarRodape(), BorderLayout.SOUTH);

        // Fonte 12 em tudo; tabela com linhas de 24 px e cabeçalho em negrito; total em negrito
        EstiloDespesa.aplicar(getContentPane());
        EstiloDespesa.estilizarTabela(tabela);
        lblTotal.setFont(EstiloDespesa.FONTE_NEGRITO);

        carregar();
        spAno.addChangeListener(e -> {
            montarMeses();
            carregar();
        });
        cbMes.addActionListener(e -> {
            if (!montandoMeses) {
                carregar();
            }
        });
    }

    // --- Montagem ---

    private JPanel criarFiltros() {
        JPanel painel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        painel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Não dá para escolher um ano em que nenhuma mensalidade venceu ainda
        spAno = new JSpinner(new SpinnerNumberModel(ultimoVencido.getYear(), 2000, ultimoVencido.getYear(), 1));
        spAno.setEditor(new JSpinner.NumberEditor(spAno, "#")); // sem o ponto de milhar (2.026)
        ((JSpinner.DefaultEditor) spAno.getEditor()).getTextField().setColumns(5);

        cbMes = new JComboBox<>();
        cbMes.setFocusable(false);
        montarMeses();

        painel.add(new TelaCaixaView.RotuloInteiro("Ano:"));
        painel.add(spAno);
        painel.add(Box.createHorizontalStrut(8));
        painel.add(new TelaCaixaView.RotuloInteiro("Até o mês:"));
        painel.add(cbMes);
        painel.add(Box.createHorizontalStrut(8));
        painel.add(new TelaCaixaView.RotuloInteiro("(só meses vencidos: a mensalidade vence no dia 10)"));
        return painel;
    }

    /** Janeiro até o último mês vencido do ano escolhido; mantém o mês escolhido se ele ainda couber. */
    private void montarMeses() {
        int ano = anoEscolhido();
        int limite = ano == ultimoVencido.getYear() ? ultimoVencido.getMonthValue() : 12;
        int anterior = cbMes.getSelectedIndex();

        montandoMeses = true;
        cbMes.removeAllItems();
        for (int m = 0; m < limite; m++) {
            cbMes.addItem(MESES[m]);
        }
        cbMes.setSelectedIndex(anterior >= 0 && anterior < limite ? anterior : limite - 1);
        montandoMeses = false;
    }

    private JScrollPane criarTabela() {
        modelo = new DefaultTableModel(
                new Object[] { "Apelido", "Nome", "Telefone", "Meses em aberto", "Qtd. meses", "Total devido" }, 0) {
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
        tabela.getColumnModel().getColumn(4).setCellRenderer(direita);
        tabela.getColumnModel().getColumn(5).setCellRenderer(direita);
        tabela.getColumnModel().getColumn(COL_TELEFONE).setCellRenderer(new RenderizadorTelefone());

        tabela.getColumnModel().getColumn(0).setPreferredWidth(150); // Apelido
        tabela.getColumnModel().getColumn(1).setPreferredWidth(250); // Nome
        fixarLargura(COL_TELEFONE, 130); // "(19) 99999-9999"
        // Meses em aberto: os 12 meses abreviados cabem em ~340 px na fonte 12
        tabela.getColumnModel().getColumn(3).setPreferredWidth(370);
        tabela.getColumnModel().getColumn(3).setMinWidth(340);
        fixarLargura(4, 90);   // Qtd. meses
        fixarLargura(5, 140);  // Total devido, com folga para "R$ 99.999,99"

        // Clique no telefone: abre a conversa no WhatsApp; mãozinha só em cima de um telefone
        tabela.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                String telefone = telefoneEm(e.getPoint());
                if (telefone != null && SwingUtilities.isLeftMouseButton(e)) {
                    WhatsAppUtil.enviarMensagem(telefone, "");
                }
            }
        });
        tabela.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override
            public void mouseMoved(java.awt.event.MouseEvent e) {
                tabela.setCursor(telefoneEm(e.getPoint()) != null
                        ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
            }
        });
        return new JScrollPane(tabela);
    }

    /** O telefone da célula sob o mouse, ou null se não for a coluna Telefone ou estiver vazia. */
    private String telefoneEm(Point ponto) {
        int linha = tabela.rowAtPoint(ponto);
        int coluna = tabela.columnAtPoint(ponto);
        if (linha < 0 || coluna != COL_TELEFONE) {
            return null;
        }
        Object valor = modelo.getValueAt(tabela.convertRowIndexToModel(linha), COL_TELEFONE);
        return valor != null && !valor.toString().isBlank() ? valor.toString() : null;
    }

    /** Telefone em azul e sublinhado, como um link, com a mesma margem das outras células. */
    private static class RenderizadorTelefone extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
            boolean temTelefone = value != null && !value.toString().isBlank();
            setText(temTelefone ? "<html><u>" + value + "</u></html>" : "");
            setForeground(isSelected ? table.getSelectionForeground() : COR_LINK);
            setToolTipText(temTelefone ? "Abrir a conversa no WhatsApp" : null);
            return this;
        }
    }

    private void fixarLargura(int coluna, int largura) {
        tabela.getColumnModel().getColumn(coluna).setPreferredWidth(largura);
        tabela.getColumnModel().getColumn(coluna).setMinWidth(largura);
        tabela.getColumnModel().getColumn(coluna).setMaxWidth(largura);
    }

    private JPanel criarRodape() {
        JPanel rodape = new JPanel(new BorderLayout());
        rodape.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));

        lblTotal = new TelaCaixaView.RotuloInteiro(" ");
        rodape.add(lblTotal, BorderLayout.NORTH);

        JPanel botoes = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        botoes.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        btnAtualizar = new TelaCaixaView.BotaoInteiro("Atualizar");
        btnAtualizar.setToolTipText("Busca de novo a lista, com os pagamentos e estornos mais recentes");
        btnAtualizar.addActionListener(e -> carregar());
        btnExportar = new TelaCaixaView.BotaoInteiro("Exportar Excel");
        btnExportar.setToolTipText("Salva esta lista numa planilha do Excel (.xlsx)");
        btnExportar.addActionListener(e -> exportar());
        JButton btnFechar = new TelaCaixaView.BotaoInteiro("Fechar");
        btnFechar.addActionListener(e -> dispose());
        botoes.add(btnAtualizar);
        botoes.add(btnExportar);
        botoes.add(btnFechar);
        rodape.add(botoes, BorderLayout.SOUTH);
        return rodape;
    }

    // --- Dados ---

    private int anoEscolhido() {
        return ((Number) spAno.getValue()).intValue();
    }

    private int mesEscolhido() {
        return cbMes.getSelectedIndex() + 1;
    }

    private void carregar() {
        modelo.setRowCount(0);
        lblTotal.setText(" ");
        btnExportar.setEnabled(false);
        int ano = anoEscolhido();
        int mes = mesEscolhido();
        try {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            RelatorioInadimplentes r = RelatorioService.inadimplentes(ano, mes);
            for (RelatorioInadimplentes.Inadimplente i : r.getInadimplentes()) {
                modelo.addRow(new Object[] { i.getApelido(), i.getNome(), i.getTelefone(), i.getMesesAbreviados(),
                        i.getQuantidadeMeses(), MoedaUtil.formatar(i.getTotalDevido()) });
            }
            int n = r.getQuantidadeInadimplentes();
            String qtd = n == 0 ? "Nenhum inadimplente" : n == 1 ? "1 inadimplente" : n + " inadimplentes";
            lblTotal.setText(qtd + " até " + r.getReferencia() + "   ·   Total devido: "
                    + MoedaUtil.formatar(r.getTotalDevido()));
            btnExportar.setEnabled(true);
        } catch (Exception ex) {
            EstiloDespesa.mensagem(this, "Erro ao carregar os inadimplentes: " + DespesaService.mensagemDeErro(ex),
                    "Inadimplentes", JOptionPane.ERROR_MESSAGE);
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    private void exportar() {
        int ano = anoEscolhido();
        int mes = mesEscolhido();
        ExportadorExcel.exportar(this, RelatorioService.urlExcelInadimplentes(ano, mes),
                RelatorioService.nomeExcelInadimplentes(ano, mes));
    }
}
