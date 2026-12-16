package br.com.cana.view;

import br.com.cana.model.ReajusteMensalidade;
import br.com.cana.service.MensalidadeService;
import br.com.cana.util.ImagemUtil;
import br.com.cana.util.MoedaUtil;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Reajuste da mensalidade (Menu Financeiro): novo valor, a partir de qual mês/ano e a lista
 * das vigências já cadastradas.
 *
 * Fluxo: preencher → prévia da API (nada é gravado) → se houver meses que ficariam quitados
 * por desconto, mostrar a lista e pedir confirmação à parte → gravar.
 * Tudo aqui exige a chave de acesso; sem ela, aparece ApiClient.MENSAGEM_SEM_CHAVE.
 * Fonte 12, no padrão das telas de despesas (EstiloDespesa).
 */
public class TelaReajusteMensalidadeView extends JFrame {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final String TITULO = "Reajustar mensalidade";
    private static final String[] MESES = {"Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho",
            "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"};
    /** Quantos meses quitados por desconto aparecem na confirmação (o resto vira "e mais N"). */
    private static final int MAX_LINHAS_LISTA = 15;

    private JTextField txtValor;
    private JComboBox<String> cbMes;
    private JSpinner spAno;
    private JButton btnReajustar, btnAtualizar;
    private DefaultTableModel modelo;

    public TelaReajusteMensalidadeView() {
        setTitle("Gestor CANA - " + TITULO);
        ImagemUtil.configurarIcone(this);
        setSize(640, 520);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        JPanel conteudo = new JPanel(new BorderLayout(0, 12));
        conteudo.setBorder(BorderFactory.createEmptyBorder(16, 20, 20, 20));

        JLabel lblTitulo = new JLabel(TITULO);
        conteudo.add(lblTitulo, BorderLayout.NORTH);

        JPanel centro = new JPanel(new BorderLayout(0, 12));
        centro.add(criarFormulario(), BorderLayout.NORTH);
        centro.add(criarListaVigencias(), BorderLayout.CENTER);
        conteudo.add(centro, BorderLayout.CENTER);
        add(conteudo, BorderLayout.CENTER);

        EstiloDespesa.aplicar(getContentPane());
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 16));

        btnReajustar.addActionListener(e -> acaoReajustar());
        btnAtualizar.addActionListener(e -> carregarVigencias());

        carregarVigencias();
    }

    private JPanel criarFormulario() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createTitledBorder("Novo valor"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 8, 4, 8);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        LocalDate hoje = LocalDate.now(FUSO_BRASIL);

        txtValor = new JTextField(10);
        txtValor.setToolTipText("Formato brasileiro, ex.: 60,00");

        cbMes = new JComboBox<>(MESES);
        cbMes.setSelectedIndex(hoje.getMonthValue() - 1);
        cbMes.setFocusable(false);

        spAno = new JSpinner(new SpinnerNumberModel(hoje.getYear(), 2000, 2100, 1));
        spAno.setEditor(new JSpinner.NumberEditor(spAno, "#")); // "2026", sem o ponto de milhar

        gbc.gridy = 0;
        gbc.gridx = 0;
        p.add(new TelaCaixaView.RotuloInteiro("Novo valor (R$) *"), gbc);
        gbc.gridx = 1;
        p.add(new TelaCaixaView.RotuloInteiro("A partir de (mês) *"), gbc);
        gbc.gridx = 2;
        p.add(new TelaCaixaView.RotuloInteiro("Ano *"), gbc);

        gbc.gridy = 1;
        gbc.gridx = 0;
        p.add(txtValor, gbc);
        gbc.gridx = 1;
        p.add(cbMes, gbc);
        gbc.gridx = 2;
        p.add(spAno, gbc);

        btnReajustar = new TelaCaixaView.BotaoInteiro("Ver prévia e reajustar...");
        gbc.gridx = 3;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.EAST;
        p.add(btnReajustar, gbc);

        JLabel lblAviso = new JLabel("<html>Muda só os meses PENDENTES do ano escolhido, do mês informado até dezembro."
                + "<br>Meses PAGOS e em D.M não mudam. Antes de gravar, a prévia mostra o que vai mudar.</html>");
        lblAviso.setForeground(new Color(110, 110, 110));
        gbc.gridy = 2;
        gbc.gridx = 0;
        gbc.gridwidth = 4;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;
        p.add(lblAviso, gbc);
        return p;
    }

    private JPanel criarListaVigencias() {
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.setBorder(BorderFactory.createTitledBorder("Vigências cadastradas"));

        modelo = new DefaultTableModel(new Object[] {"A partir de", "Valor", "Cadastrada em"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable tabela = new JTable(modelo);
        tabela.getTableHeader().setReorderingAllowed(false);
        tabela.setFocusable(false);
        EstiloDespesa.estilizarTabela(tabela);
        tabela.getColumnModel().getColumn(0).setCellRenderer(EstiloDespesa.celula(SwingConstants.LEFT));
        tabela.getColumnModel().getColumn(1).setCellRenderer(EstiloDespesa.celula(SwingConstants.RIGHT));
        tabela.getColumnModel().getColumn(2).setCellRenderer(EstiloDespesa.celula(SwingConstants.CENTER));
        p.add(new JScrollPane(tabela), BorderLayout.CENTER);

        btnAtualizar = new TelaCaixaView.BotaoInteiro("Atualizar");
        JPanel rodape = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        rodape.add(btnAtualizar);
        p.add(rodape, BorderLayout.SOUTH);
        return p;
    }

    private void carregarVigencias() {
        modelo.setRowCount(0);
        try {
            List<ReajusteMensalidade.Vigencia> lista = MensalidadeService.valores();
            // A mais recente primeiro
            for (int i = lista.size() - 1; i >= 0; i--) {
                ReajusteMensalidade.Vigencia v = lista.get(i);
                modelo.addRow(new Object[] {v.getReferencia(), MoedaUtil.formatar(v.getValor()),
                        formatarDataHora(v.getCriadoEm())});
            }
        } catch (Exception ex) {
            EstiloDespesa.mensagem(this, ex.getMessage(), TITULO, JOptionPane.WARNING_MESSAGE);
        }
    }

    private void acaoReajustar() {
        BigDecimal valor;
        try {
            valor = MoedaUtil.ler(txtValor.getText());
        } catch (IllegalArgumentException ex) {
            EstiloDespesa.mensagem(this, ex.getMessage(), TITULO, JOptionPane.WARNING_MESSAGE);
            txtValor.requestFocus();
            return;
        }
        if (valor == null || valor.signum() <= 0) {
            EstiloDespesa.mensagem(this, "Informe o novo valor da mensalidade (maior que zero).", TITULO,
                    JOptionPane.WARNING_MESSAGE);
            txtValor.requestFocus();
            return;
        }
        int mes = cbMes.getSelectedIndex() + 1;
        int ano = ((Number) spAno.getValue()).intValue();

        // 1) Prévia: a API calcula o que vai mudar, sem gravar nada
        ReajusteMensalidade.Previa previa;
        try {
            previa = MensalidadeService.previa(ano, mes, valor);
        } catch (Exception ex) {
            EstiloDespesa.mensagem(this, ex.getMessage(), TITULO, JOptionPane.WARNING_MESSAGE);
            return;
        }

        String texto = "Prévia do reajuste:\n\n" + quebrar(previa.getResumo())
                + (previa.isVigenciaExistente()
                        ? "\n\nJá existe uma vigência para " + MESES[mes - 1].toLowerCase() + "/" + ano
                                + ": o valor dela será trocado."
                        : "")
                + "\n\nConfirmar o reajuste?";
        if (EstiloDespesa.confirmar(this, texto, TITULO, JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }

        // 2) Meses que ficariam quitados por desconto: lista em destaque e confirmação à parte
        boolean confirmarDescontos = false;
        if (!previa.getQuitadosPorDesconto().isEmpty()) {
            if (!confirmarQuitados(previa.getQuitadosPorDesconto())) {
                return;
            }
            confirmarDescontos = true;
        }

        // 3) Grava
        try {
            gravar(ano, mes, valor, confirmarDescontos);
        } catch (MensalidadeService.DescontosAConfirmarException ex) {
            // Alguém mudou um desconto entre a prévia e a gravação: mostra a lista nova
            if (confirmarQuitados(ex.getConflito().getQuitadosPorDesconto())) {
                try {
                    gravar(ano, mes, valor, true);
                } catch (Exception ex2) {
                    EstiloDespesa.mensagem(this, ex2.getMessage(), TITULO, JOptionPane.WARNING_MESSAGE);
                }
            }
        } catch (Exception ex) {
            EstiloDespesa.mensagem(this, ex.getMessage(), TITULO, JOptionPane.WARNING_MESSAGE);
        }
    }

    private void gravar(int ano, int mes, BigDecimal valor, boolean confirmarDescontos) throws Exception {
        ReajusteMensalidade.Previa feito = MensalidadeService.reajustar(ano, mes, valor, confirmarDescontos);
        carregarVigencias();
        txtValor.setText("");
        EstiloDespesa.mensagem(this, "Reajuste gravado.\n\n" + quebrar(feito.getResumo()), TITULO,
                JOptionPane.INFORMATION_MESSAGE);
    }

    /** Lista os meses que vão quitar por desconto e pede confirmação. */
    private boolean confirmarQuitados(List<ReajusteMensalidade.QuitadoPorDesconto> quitados) {
        StringBuilder sb = new StringBuilder();
        int n = quitados.size();
        sb.append(n == 1 ? "1 mês ficará quitado por desconto:" : n + " meses ficarão quitados por desconto:")
                .append("\n\n");
        for (int i = 0; i < Math.min(n, MAX_LINHAS_LISTA); i++) {
            ReajusteMensalidade.QuitadoPorDesconto q = quitados.get(i);
            sb.append("• ").append(q.getJogador()).append(" - ").append(q.getReferencia())
                    .append(": desconto de ").append(MoedaUtil.formatar(q.getDesconto()))
                    .append(" limitado a ").append(MoedaUtil.formatar(q.getDescontoNovo())).append('\n');
        }
        if (n > MAX_LINHAS_LISTA) {
            sb.append("• ... e mais ").append(n - MAX_LINHAS_LISTA).append('\n');
        }
        sb.append("\nO desconto passa a ser igual à nova mensalidade e o mês fica PAGO com R$ 0,00 (Desc. 100%).")
                .append("\n\nConfirmar e quitar esses meses?");
        return EstiloDespesa.confirmar(this, sb.toString(), "Atenção: meses quitados por desconto",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    /** Quebra o resumo em linhas de até ~90 caracteres (a mensagem mostra uma linha por JLabel). */
    static String quebrar(String texto) {
        if (texto == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int tamanhoLinha = 0;
        for (String palavra : texto.split(" ")) {
            if (tamanhoLinha > 0 && tamanhoLinha + palavra.length() + 1 > 90) {
                sb.append('\n');
                tamanhoLinha = 0;
            } else if (tamanhoLinha > 0) {
                sb.append(' ');
                tamanhoLinha++;
            }
            sb.append(palavra);
            tamanhoLinha += palavra.length();
        }
        return sb.toString();
    }

    /** "2026-12-15T10:20:30.123" → "15/12/2026 10:20". */
    private static String formatarDataHora(String iso) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        try {
            return LocalDateTime.parse(iso).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
        } catch (Exception e) {
            return iso;
        }
    }
}
