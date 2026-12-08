package br.com.cana.view;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;

/**
 * Fonte das telas de despesas (FormDespesaView e DialogBuscaDespesaView).
 * Aplicada componente a componente, sem mexer no UIManager, para não alterar as outras telas.
 */
final class EstiloDespesa {

    // Mesma família de fonte usada nas outras telas do sistema
    static final Font FONTE = new Font("SansSerif", Font.PLAIN, 12);
    static final Font FONTE_NEGRITO = new Font("SansSerif", Font.BOLD, 12);
    static final int ALTURA_LINHA_TABELA = 24;

    private EstiloDespesa() {
    }

    /** Aplica a fonte 12 em todos os componentes dentro do container (rótulos, campos, combos, botões...). */
    static void aplicar(Container container) {
        container.setFont(FONTE);
        for (Component c : container.getComponents()) {
            c.setFont(FONTE);
            if (c instanceof Container filho) {
                aplicar(filho);
            }
        }
    }

    /** Tabela com fonte 12, linhas de 24 px e cabeçalho em negrito. */
    static void estilizarTabela(JTable tabela) {
        tabela.setFont(FONTE);
        tabela.setRowHeight(ALTURA_LINHA_TABELA);
        JTableHeader cabecalho = tabela.getTableHeader();
        cabecalho.setFont(FONTE_NEGRITO);
        cabecalho.setPreferredSize(new Dimension(cabecalho.getPreferredSize().width, ALTURA_LINHA_TABELA + 2));
    }

    /**
     * Renderizador com margem interna de 6 px dos dois lados, para o texto não encostar
     * na grade (sem ela, o último dígito dos valores alinhados à direita ficava cortado).
     */
    static DefaultTableCellRenderer celula(int alinhamento) {
        DefaultTableCellRenderer r = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                    boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
                // Texto completo ao passar o mouse (ex.: nome maior que a coluna)
                setToolTipText(value != null && !value.toString().isBlank() ? value.toString() : null);
                return this;
            }
        };
        r.setHorizontalAlignment(alinhamento);
        return r;
    }

    /** Igual ao JOptionPane.showMessageDialog, mas com a fonte 12 no texto e nos botões. */
    static void mensagem(Component pai, String texto, String titulo, int tipo) {
        JOptionPane painel = new JOptionPane(texto(texto), tipo);
        mostrar(painel, pai, titulo);
    }

    static void mensagem(Component pai, String texto) {
        mensagem(pai, texto, "Despesas", JOptionPane.INFORMATION_MESSAGE);
    }

    /** Igual ao JOptionPane.showConfirmDialog; devolve YES_OPTION, NO_OPTION ou CLOSED_OPTION. */
    static int confirmar(Component pai, String texto, String titulo, int opcoes, int tipo) {
        JOptionPane painel = new JOptionPane(texto(texto), tipo, opcoes);
        mostrar(painel, pai, titulo);
        Object escolha = painel.getValue();
        return escolha instanceof Integer i ? i : JOptionPane.CLOSED_OPTION;
    }

    /**
     * Mensagem com botões próprios (ex.: "Abrir arquivo" e "Fechar").
     * Devolve o índice do botão escolhido, ou -1 se a janela foi fechada no X.
     * Os botões medem o texto inteiro (BotaoInteiro), para não cortar com a escala de tela.
     */
    static int escolher(Component pai, String texto, String titulo, int tipo, String... opcoes) {
        JButton[] botoes = new JButton[opcoes.length];
        for (int i = 0; i < opcoes.length; i++) {
            botoes[i] = new TelaCaixaView.BotaoInteiro(opcoes[i]);
        }
        JOptionPane painel = new JOptionPane(texto(texto), tipo, JOptionPane.DEFAULT_OPTION, null, botoes, botoes[0]);
        for (JButton b : botoes) {
            b.addActionListener(e -> painel.setValue(b));
        }
        mostrar(painel, pai, titulo);
        Object escolha = painel.getValue();
        for (int i = 0; i < botoes.length; i++) {
            if (botoes[i] == escolha) {
                return i;
            }
        }
        return -1;
    }

    /**
     * O texto da mensagem já como componente, uma linha por JLabel com a fonte 12.
     * Passando a String direto, o JOptionPane media o texto com a fonte padrão e
     * cortava o fim das linhas mais longas.
     */
    private static JComponent texto(String texto) {
        JPanel linhas = new JPanel(new GridLayout(0, 1, 0, 2));
        linhas.setOpaque(false);
        for (String linha : String.valueOf(texto).split("\n", -1)) {
            JLabel lbl = new JLabel(linha.isEmpty() ? " " : linha);
            lbl.setFont(FONTE);
            linhas.add(lbl);
        }
        return linhas;
    }

    private static void mostrar(JOptionPane painel, Component pai, String titulo) {
        aplicar(painel); // botões (OK, Sim, Não) com a fonte 12
        JDialog dialogo = painel.createDialog(pai, titulo);
        dialogo.pack();
        dialogo.setVisible(true);
        dialogo.dispose();
    }
}
