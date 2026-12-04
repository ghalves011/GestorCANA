package br.com.cana.view;

import br.com.cana.model.PrestacaoContas;
import br.com.cana.service.CaixaService;
import br.com.cana.service.DespesaService;
import br.com.cana.util.WhatsAppUtil;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.time.YearMonth;
import java.time.ZoneId;

/**
 * Prestação de contas (RF31, RN22, RN23): o texto pronto para o tesoureiro mandar no WhatsApp.
 *
 * - O mês só pode ser um já finalizado (anterior ao mês atual em São Paulo); a API também confere.
 * - O texto vem montado da API (igual ao do mobile) e fica numa área EDITÁVEL.
 * - "Copiar" e "Enviar pelo WhatsApp" usam o texto da área, já com as alterações feitas aqui.
 */
public class DialogPrestacaoContasView extends JDialog {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final String[] MESES = { "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho",
            "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro" };
    // Quantos meses finalizados aparecem na lista (do mais recente para o mais antigo)
    private static final int MESES_NA_LISTA = 36;

    private JComboBox<MesOpcao> cbMes;
    private JTextArea txtTexto;
    private JLabel lblResumo;

    // O texto como veio da API, para avisar antes de descartar alterações ao trocar de mês
    private String textoGerado = "";
    private MesOpcao mesCarregado;

    public DialogPrestacaoContasView(Frame parent) {
        super(parent, "Prestação de contas", true);
        setSize(640, 640);
        setMinimumSize(new Dimension(560, 480));
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout());

        add(criarTopo(), BorderLayout.NORTH);
        add(criarAreaTexto(), BorderLayout.CENTER);
        add(criarRodape(), BorderLayout.SOUTH);

        EstiloDespesa.aplicar(getContentPane());
        txtTexto.setFont(fonteDoTexto());

        carregar();
        cbMes.addActionListener(e -> trocarMes());
    }

    // --- Montagem ---

    private JPanel criarTopo() {
        JPanel painel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        painel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Só meses já finalizados: do mês passado para trás
        cbMes = new JComboBox<>();
        cbMes.setFocusable(false);
        YearMonth atual = YearMonth.now(FUSO_BRASIL);
        for (int i = 1; i <= MESES_NA_LISTA; i++) {
            cbMes.addItem(new MesOpcao(atual.minusMonths(i)));
        }

        painel.add(new TelaCaixaView.RotuloInteiro("Mês:"));
        painel.add(cbMes);
        painel.add(Box.createHorizontalStrut(8));
        painel.add(new TelaCaixaView.RotuloInteiro("(só meses já finalizados)"));
        return painel;
    }

    private JScrollPane criarAreaTexto() {
        txtTexto = new JTextArea();
        txtTexto.setEditable(true);
        txtTexto.setLineWrap(true);
        txtTexto.setWrapStyleWord(true);
        txtTexto.setMargin(new Insets(8, 8, 8, 8));
        JScrollPane scroll = new JScrollPane(txtTexto);
        scroll.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(0, 10, 0, 10), scroll.getBorder()));
        return scroll;
    }

    private JPanel criarRodape() {
        JPanel rodape = new JPanel(new BorderLayout());
        rodape.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));

        lblResumo = new JLabel(" ");
        rodape.add(lblResumo, BorderLayout.NORTH);

        JPanel botoes = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        botoes.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        // Botões que se ajustam ao texto (não cortam com a escala de tela do Windows)
        JButton btnCopiar = new TelaCaixaView.BotaoInteiro("Copiar");
        JButton btnWhatsApp = new TelaCaixaView.BotaoInteiro("Enviar pelo WhatsApp");
        JButton btnFechar = new TelaCaixaView.BotaoInteiro("Fechar");
        for (JButton b : new JButton[] { btnCopiar, btnWhatsApp, btnFechar }) {
            botoes.add(b);
        }
        btnWhatsApp.setToolTipText("Abre o WhatsApp Web com o texto preenchido; escolha o grupo lá");
        btnCopiar.addActionListener(e -> acaoCopiar());
        btnWhatsApp.addActionListener(e -> acaoWhatsApp());
        btnFechar.addActionListener(e -> dispose());
        rodape.add(botoes, BorderLayout.SOUTH);
        return rodape;
    }

    /**
     * Fonte 12 da área de texto. A SansSerif do Java não desenha alguns emojis do texto (ex.: 🩹);
     * a Segoe UI Emoji do Windows desenha todos, então ela é usada quando existir.
     * Só muda o desenho na tela: o texto copiado e enviado é sempre o mesmo.
     */
    private static Font fonteDoTexto() {
        String amostra = "Prestação – 🔵🔴👥✅❌🩹💸💰🤝•";
        if (EstiloDespesa.FONTE.canDisplayUpTo(amostra) == -1) {
            return EstiloDespesa.FONTE;
        }
        Font emoji = new Font("Segoe UI Emoji", Font.PLAIN, 12);
        return "Segoe UI Emoji".equals(emoji.getFamily()) && emoji.canDisplayUpTo(amostra) == -1
                ? emoji
                : EstiloDespesa.FONTE;
    }

    // --- Ações ---

    /** Troca de mês: se o texto foi alterado, confirma antes de descartar. */
    private void trocarMes() {
        MesOpcao escolhido = (MesOpcao) cbMes.getSelectedItem();
        if (escolhido == null || escolhido.equals(mesCarregado)) {
            return;
        }
        if (foiEditado()) {
            int r = EstiloDespesa.confirmar(this, "O texto foi alterado. Descartar as alterações e gerar o de "
                    + escolhido + "?", "Prestação de contas", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (r != JOptionPane.YES_OPTION) {
                cbMes.setSelectedItem(mesCarregado); // volta sem disparar nova carga (mesmo item)
                return;
            }
        }
        carregar();
    }

    private void carregar() {
        MesOpcao opcao = (MesOpcao) cbMes.getSelectedItem();
        if (opcao == null) {
            return;
        }
        try {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            PrestacaoContas p = CaixaService.prestacaoContas(opcao.mes.getYear(), opcao.mes.getMonthValue());
            textoGerado = p.getTexto() != null ? p.getTexto() : "";
            txtTexto.setText(textoGerado);
            txtTexto.setCaretPosition(0);
            lblResumo.setText("Adimplentes: " + p.getAdimplentes() + "   ·   Inadimplentes: " + p.getInadimplentes()
                    + "   ·   D.M: " + p.getDm() + "   (sem goleiros e avulsos)");
        } catch (Exception ex) {
            textoGerado = "";
            txtTexto.setText("");
            lblResumo.setText(" ");
            EstiloDespesa.mensagem(this, "Erro ao gerar a prestação de contas: " + DespesaService.mensagemDeErro(ex),
                    "Prestação de contas", JOptionPane.ERROR_MESSAGE);
        } finally {
            mesCarregado = opcao;
            setCursor(Cursor.getDefaultCursor());
        }
    }

    private boolean foiEditado() {
        return !txtTexto.getText().isBlank() && !txtTexto.getText().equals(textoGerado);
    }

    /** O texto da área (com as alterações), com as quebras de linha padronizadas em "\n". */
    private String textoAtual() {
        return txtTexto.getText().replace("\r\n", "\n");
    }

    private void acaoCopiar() {
        String texto = textoAtual();
        if (texto.isBlank()) {
            EstiloDespesa.mensagem(this, "Não há texto para copiar.", "Prestação de contas",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(texto), null);
        EstiloDespesa.mensagem(this, "Texto copiado, é só colar no WhatsApp", "Prestação de contas",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void acaoWhatsApp() {
        String texto = textoAtual();
        if (texto.isBlank()) {
            EstiloDespesa.mensagem(this, "Não há texto para enviar.", "Prestação de contas",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        // Sem telefone: o WhatsApp Web abre com o texto e o tesoureiro escolhe o grupo
        WhatsAppUtil.enviarMensagem(texto);
    }

    /** Item do combo: "Novembro/2026". */
    private static final class MesOpcao {
        private final YearMonth mes;

        MesOpcao(YearMonth mes) {
            this.mes = mes;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof MesOpcao outro && outro.mes.equals(mes);
        }

        @Override
        public int hashCode() {
            return mes.hashCode();
        }

        @Override
        public String toString() {
            return MESES[mes.getMonthValue() - 1] + "/" + mes.getYear();
        }
    }
}
