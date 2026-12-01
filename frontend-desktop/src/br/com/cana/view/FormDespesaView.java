package br.com.cana.view;

import br.com.cana.model.Despesa;
import br.com.cana.model.TipoDespesa;
import br.com.cana.service.DespesaService;
import br.com.cana.util.ImagemUtil;
import br.com.cana.util.MoedaUtil;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.text.JTextComponent;
import javax.swing.text.MaskFormatter;
import java.awt.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cadastro de despesas (RF13-RF16), no mesmo padrão do cadastro de jogadores.
 *
 * - A tela abre numa despesa NOVA, em branco (só a data começa com hoje).
 * - Depois de salvar, mostra o que foi gravado e volta limpa para "nova despesa":
 *   nada do lançamento anterior é lembrado ou sugerido.
 * - A pesquisa fica separada (DialogBuscaDespesaView). A despesa escolhida lá abre
 *   aqui para editar, e só então aparece o botão Excluir.
 */
public class FormDespesaView extends JFrame {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA_BR =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private static final String ROTULO_DESCRICAO_OPCIONAL = "Descrição (opcional)";
    private static final String ROTULO_DESCRICAO_OBRIGATORIA = "Descrição (obrigatória para Outros) *";

    // null = despesa nova; preenchido = editando a despesa escolhida na pesquisa
    private Integer idEmEdicao;
    private List<TipoDespesa> tipos = new ArrayList<>();

    // Toolbar
    private JButton btnGravar, btnCancelar, btnExcluir, btnPesquisa;

    // Formulário
    private JLabel lblModo, lblDescricao, lblTotal;
    private JTextField txtNome, txtQuantidade, txtValorUnitario;
    private JFormattedTextField txtData;
    private JComboBox<TipoDespesa> cbTipo;
    private JTextArea txtDescricao;

    public FormDespesaView() {
        setTitle("Gestor CANA - Despesas");
        ImagemUtil.configurarIcone(this);
        setSize(800, 600);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        configurarToolbar();

        UIManager.put("Button.focus", new Color(0, 0, 0, 0));
        UIManager.put("ComboBox.focus", new Color(0, 0, 0, 0));

        JPanel conteudo = new JPanel(new BorderLayout());
        lblModo = new JLabel();
        lblModo.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblModo.setBorder(BorderFactory.createEmptyBorder(16, 30, 0, 30));
        conteudo.add(lblModo, BorderLayout.NORTH);
        conteudo.add(criarPainelFormulario(), BorderLayout.CENTER);
        add(conteudo, BorderLayout.CENTER);

        // Fonte 12 em toda a tela (toolbar, rótulos, campos, combo); só o título
        // e o valor do total continuam maiores, como destaque.
        EstiloDespesa.aplicar(getContentPane());
        lblModo.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblTotal.setFont(new Font("SansSerif", Font.BOLD, 20));

        carregarTipos();
        novaDespesa();
    }

    private void configurarToolbar() {
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBackground(new Color(230, 230, 230));

        btnGravar = criarBotaoToolbar("Gravar");
        btnCancelar = criarBotaoToolbar("Cancelar");
        btnCancelar.setToolTipText("Descarta o que foi digitado e volta para uma despesa nova");
        btnExcluir = criarBotaoToolbar("Excluir");
        btnExcluir.setVisible(false); // só aparece ao editar uma despesa escolhida na pesquisa
        btnPesquisa = criarBotaoToolbar("Pesquisa");

        toolbar.add(btnGravar);
        toolbar.add(btnCancelar);
        toolbar.add(btnExcluir);
        toolbar.add(btnPesquisa);

        add(toolbar, BorderLayout.NORTH);

        btnGravar.addActionListener(e -> acaoSalvar());
        btnCancelar.addActionListener(e -> novaDespesa());
        btnExcluir.addActionListener(e -> acaoExcluir());
        btnPesquisa.addActionListener(e -> acaoPesquisar());
    }

    private JPanel criarPainelFormulario() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 20, 20, 20));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.NORTH;

        // Linha 1: Nome, Data, Tipo
        txtNome = new JTextField(30);
        limitarTexto(txtNome, 100, null);

        txtData = criarCampoFormatado("##/##/####");
        // Mantém o que foi digitado ao sair do campo (o padrão do Swing desfaz em silêncio)
        txtData.setFocusLostBehavior(JFormattedTextField.PERSIST);

        cbTipo = new JComboBox<>();
        cbTipo.setFocusable(false);
        cbTipo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value == null) {
                    setText(" - Selecione o tipo - ");
                }
                return this;
            }
        });
        cbTipo.addActionListener(e -> atualizarRotuloDescricao());

        adicionarCampo(p, "Nome (item) *", txtNome, gbc, 0, 0, 2);
        adicionarCampo(p, "Data *", txtData, gbc, 0, 2, 1);
        adicionarCampo(p, "Tipo *", cbTipo, gbc, 0, 3, 1);

        // Linha 2: Quantidade, Valor unitário, Total
        txtQuantidade = new JTextField(6);
        limitarTexto(txtQuantidade, 9, "\\d*");

        txtValorUnitario = new JTextField(10);
        limitarTexto(txtValorUnitario, 16, "[\\d.,]*");
        txtValorUnitario.setToolTipText("Formato brasileiro, ex.: 120,00 ou 1.200,50");
        txtValorUnitario.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent evt) {
                padronizarValorDigitado();
            }
        });

        lblTotal = new JLabel();
        lblTotal.setFont(new Font("SansSerif", Font.BOLD, 20));

        adicionarCampo(p, "Quantidade *", txtQuantidade, gbc, 1, 0, 1);
        adicionarCampo(p, "Valor unitário (R$) *", txtValorUnitario, gbc, 1, 1, 1);
        adicionarCampo(p, "Total (quantidade × valor unitário)", lblTotal, gbc, 1, 2, 2);

        DocumentListener recalcular = new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { atualizarTotal(); }
            public void removeUpdate(DocumentEvent e) { atualizarTotal(); }
            public void changedUpdate(DocumentEvent e) { atualizarTotal(); }
        };
        txtQuantidade.getDocument().addDocumentListener(recalcular);
        txtValorUnitario.getDocument().addDocumentListener(recalcular);

        // Linha 3: Descrição (largura toda)
        txtDescricao = new JTextArea(4, 30);
        txtDescricao.setLineWrap(true);
        txtDescricao.setWrapStyleWord(true);
        txtDescricao.setFont(txtNome.getFont());
        // Tab sai do campo em vez de inserir tabulação
        txtDescricao.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
        txtDescricao.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        limitarTexto(txtDescricao, 500, null);
        JScrollPane scrollDescricao = new JScrollPane(txtDescricao);

        lblDescricao = adicionarCampo(p, ROTULO_DESCRICAO_OPCIONAL, scrollDescricao, gbc, 2, 0, 4);

        // Empurra os campos para o topo
        gbc.gridy = 6;
        gbc.gridx = 0;
        gbc.gridwidth = 4;
        gbc.weighty = 1.0;
        p.add(Box.createVerticalGlue(), gbc);

        return p;
    }

    // --- Lógica de Ações ---

    /** Formulário limpo, pronto para lançar. Só a data começa preenchida (hoje). */
    private void novaDespesa() {
        idEmEdicao = null;
        txtNome.setText("");
        txtData.setValue(LocalDate.now(FUSO_BRASIL).format(DATA_BR));
        cbTipo.setSelectedIndex(-1);
        txtQuantidade.setText("");
        txtValorUnitario.setText("");
        txtDescricao.setText("");
        atualizarTotal();
        atualizarRotuloDescricao();
        atualizarModo();
        txtNome.requestFocusInWindow();
    }

    private void acaoSalvar() {
        btnGravar.requestFocusInWindow();

        Despesa d = new Despesa();
        d.setId(idEmEdicao);
        d.setNome(txtNome.getText().trim());
        d.setDescricao(txtDescricao.getText().trim().isEmpty() ? null : txtDescricao.getText().trim());
        TipoDespesa tipo = (TipoDespesa) cbTipo.getSelectedItem();
        d.setTipo(tipo != null ? tipo.getValor() : null);

        // Só barra aqui o que não dá para converter; as regras (obrigatórios, Outros,
        // data futura, valor > 0...) vêm da API, campo a campo.
        String textoData = txtData.getText();
        if (!textoData.replaceAll("[^0-9]", "").isEmpty()) {
            try {
                d.setData(LocalDate.parse(textoData, DATA_BR));
            } catch (DateTimeParseException ex) {
                avisarCampo(txtData, "Data inválida. Use o formato dd/mm/aaaa.");
                return;
            }
        }

        String textoQtd = txtQuantidade.getText().trim();
        if (!textoQtd.isEmpty()) {
            try {
                d.setQuantidade(Integer.parseInt(textoQtd));
            } catch (NumberFormatException ex) {
                avisarCampo(txtQuantidade, "Quantidade inválida.");
                return;
            }
        }

        try {
            d.setValorUnitario(MoedaUtil.ler(txtValorUnitario.getText()));
        } catch (IllegalArgumentException ex) {
            avisarCampo(txtValorUnitario, ex.getMessage());
            return;
        }

        boolean edicao = idEmEdicao != null;
        try {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            Despesa salva = DespesaService.salvar(d);
            setCursor(Cursor.getDefaultCursor());

            if (salva == null || salva.getId() == null) {
                EstiloDespesa.mensagem(this, "A despesa NÃO foi salva: resposta inesperada da API.",
                        "Erro", JOptionPane.ERROR_MESSAGE);
                return;
            }

            // Confirma com os dados que a API gravou de verdade
            EstiloDespesa.mensagem(this,
                    (edicao ? "Despesa alterada: " : "Despesa salva: ") + DespesaService.resumo(salva),
                    "Despesas", JOptionPane.INFORMATION_MESSAGE);
            novaDespesa();

        } catch (Exception ex) {
            setCursor(Cursor.getDefaultCursor());
            mostrarErrosDaApi("A despesa NÃO foi salva.", ex);
        }
    }

    private void acaoPesquisar() {
        DialogBuscaDespesaView dialog = new DialogBuscaDespesaView(this, tipos);
        dialog.setVisible(true);

        Integer id = dialog.getIdSelecionado();
        if (id == null) {
            return;
        }
        try {
            // Busca de novo para editar o que está gravado agora
            Despesa d = DespesaService.buscar(id);
            if (d == null) {
                EstiloDespesa.mensagem(this, "Esta despesa não existe mais (pode ter sido excluída).",
                        "Despesas", JOptionPane.WARNING_MESSAGE);
                return;
            }
            preencherCampos(d);
        } catch (Exception ex) {
            EstiloDespesa.mensagem(this, DespesaService.mensagemDeErro(ex), "Erro",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void acaoExcluir() {
        if (idEmEdicao == null) {
            return;
        }
        String nome = txtNome.getText().trim();
        int confirma = EstiloDespesa.confirmar(this,
                "Deseja realmente excluir a despesa \"" + nome + "\"?\nEsta ação não pode ser desfeita.",
                "Confirmação", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirma != JOptionPane.YES_OPTION) {
            return; // cancelar mantém a despesa e o formulário como estão
        }

        try {
            DespesaService.excluir(idEmEdicao);
            EstiloDespesa.mensagem(this, "Despesa excluída: " + nome, "Despesas",
                    JOptionPane.INFORMATION_MESSAGE);
            novaDespesa();
        } catch (Exception ex) {
            EstiloDespesa.mensagem(this, "A despesa NÃO foi excluída.\n\n" + DespesaService.mensagemDeErro(ex),
                    "Erro", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void preencherCampos(Despesa d) {
        idEmEdicao = d.getId();
        txtNome.setText(d.getNome());
        txtData.setValue(d.getData() != null ? d.getData().format(DATA_BR) : null);
        selecionarTipo(d.getTipo());
        txtQuantidade.setText(d.getQuantidade() != null ? String.valueOf(d.getQuantidade()) : "");
        txtValorUnitario.setText(d.getValorUnitario() != null ? MoedaUtil.formatarSemSimbolo(d.getValorUnitario()) : "");
        txtDescricao.setText(d.getDescricao() != null ? d.getDescricao() : "");
        txtDescricao.setCaretPosition(0);
        atualizarTotal();
        atualizarRotuloDescricao();
        atualizarModo();
    }

    // --- Auxiliares da tela ---

    private void carregarTipos() {
        try {
            tipos = DespesaService.listarTipos();
        } catch (Exception ex) {
            tipos = new ArrayList<>();
            EstiloDespesa.mensagem(this,
                    "Erro ao carregar os tipos de despesa da API: " + DespesaService.mensagemDeErro(ex), "Erro",
                    JOptionPane.ERROR_MESSAGE);
        }
        cbTipo.removeAllItems();
        for (TipoDespesa t : tipos) {
            cbTipo.addItem(t);
        }
        cbTipo.setSelectedIndex(-1);
    }

    private void selecionarTipo(String valor) {
        for (int i = 0; i < cbTipo.getItemCount(); i++) {
            if (cbTipo.getItemAt(i).getValor().equals(valor)) {
                cbTipo.setSelectedIndex(i);
                return;
            }
        }
        cbTipo.setSelectedIndex(-1);
    }

    /** Título e botão Excluir conforme o modo (nova x edição). */
    private void atualizarModo() {
        boolean edicao = idEmEdicao != null;
        lblModo.setText(edicao ? "Editando despesa" : "Nova despesa");
        lblModo.setForeground(edicao ? ImagemUtil.COR_AZUL_GRADIENTE : Color.DARK_GRAY);
        btnExcluir.setVisible(edicao);
        btnCancelar.setText(edicao ? "Cancelar edição" : "Cancelar");
    }

    /** RN05: com o tipo Outros a descrição passa a ser obrigatória. */
    private void atualizarRotuloDescricao() {
        TipoDespesa tipo = (TipoDespesa) cbTipo.getSelectedItem();
        boolean outros = tipo != null && tipo.isOutros();
        lblDescricao.setText(outros ? ROTULO_DESCRICAO_OBRIGATORIA : ROTULO_DESCRICAO_OPCIONAL);
        lblDescricao.setForeground(outros ? new Color(0xB00020) : UIManager.getColor("Label.foreground"));
    }

    /** RF16: total = quantidade × valor unitário, recalculado a cada tecla (só para mostrar). */
    private void atualizarTotal() {
        BigDecimal total = null;
        try {
            String qtd = txtQuantidade.getText().trim();
            BigDecimal valor = MoedaUtil.ler(txtValorUnitario.getText());
            if (!qtd.isEmpty() && valor != null) {
                total = valor.multiply(new BigDecimal(qtd)).setScale(2, RoundingMode.HALF_EVEN);
            }
        } catch (IllegalArgumentException ignorado) {
            // valor ainda incompleto ou inválido: mostra o traço
        }
        lblTotal.setText(total != null ? MoedaUtil.formatar(total) : "R$ —");
    }

    /** "120" vira "120,00" ao sair do campo; texto inválido fica como está para o aviso do Gravar. */
    private void padronizarValorDigitado() {
        try {
            BigDecimal valor = MoedaUtil.ler(txtValorUnitario.getText());
            if (valor != null) {
                txtValorUnitario.setText(MoedaUtil.formatarSemSimbolo(valor));
            }
        } catch (IllegalArgumentException ignorado) {
        }
    }

    private void avisarCampo(JComponent campo, String mensagem) {
        EstiloDespesa.mensagem(this, mensagem, "Erro de Validação", JOptionPane.ERROR_MESSAGE);
        campo.requestFocusInWindow();
    }

    /** Mostra as mensagens da API (uma por campo, sem stack trace) e leva o foco ao 1º campo com erro. */
    private void mostrarErrosDaApi(String titulo, Exception ex) {
        Map<String, String> erros = DespesaService.errosPorCampo(ex);
        StringBuilder sb = new StringBuilder(titulo).append("\n\n");
        for (String msg : erros.values()) {
            sb.append(erros.size() > 1 ? "• " : "").append(msg).append('\n');
        }
        EstiloDespesa.mensagem(this, sb.toString().trim(), "Erro", JOptionPane.ERROR_MESSAGE);

        Map<String, JComponent> campos = new LinkedHashMap<>();
        campos.put("nome", txtNome);
        campos.put("data", txtData);
        campos.put("tipo", cbTipo);
        campos.put("quantidade", txtQuantidade);
        campos.put("valorUnitario", txtValorUnitario);
        campos.put("descricao", txtDescricao);
        for (String campo : erros.keySet()) {
            if (campos.containsKey(campo)) {
                campos.get(campo).requestFocusInWindow();
                break;
            }
        }
    }

    // --- Métodos Auxiliares (mesmo layout do FormJogadorView) ---

    /** Devolve o JLabel do título, para a descrição poder trocar o texto. */
    private JLabel adicionarCampo(JPanel p, String label, JComponent comp, GridBagConstraints gbc, int y, int x,
            int width) {
        gbc.gridy = y * 2;
        gbc.gridx = x;
        gbc.gridwidth = width;
        gbc.weightx = 1.0;
        gbc.weighty = 0;
        gbc.insets = new Insets(12, 10, 1, 10);
        JLabel titulo = new JLabel(label);
        p.add(titulo, gbc);

        gbc.gridy = (y * 2) + 1;
        gbc.insets = new Insets(0, 10, 12, 10);
        gbc.ipady = 12;
        p.add(comp, gbc);
        gbc.ipady = 0;
        return titulo;
    }

    private JButton criarBotaoToolbar(String texto) {
        JButton btn = new JButton(texto);
        btn.setVerticalTextPosition(SwingConstants.BOTTOM);
        btn.setHorizontalTextPosition(SwingConstants.CENTER);
        btn.setFocusable(false);
        return btn;
    }

    private JFormattedTextField criarCampoFormatado(String mascara) {
        try {
            MaskFormatter mf = new MaskFormatter(mascara);
            mf.setPlaceholderCharacter('_');
            return new JFormattedTextField(mf);
        } catch (Exception e) {
            return new JFormattedTextField();
        }
    }

    /** Limita o tamanho do texto e, se houver regex, só aceita os caracteres permitidos. */
    private static void limitarTexto(JTextComponent campo, int maximo, String permitido) {
        ((AbstractDocument) campo.getDocument()).setDocumentFilter(new DocumentFilter() {
            @Override
            public void insertString(FilterBypass fb, int offset, String texto, AttributeSet attr)
                    throws BadLocationException {
                replace(fb, offset, 0, texto, attr);
            }

            @Override
            public void replace(FilterBypass fb, int offset, int length, String texto, AttributeSet attrs)
                    throws BadLocationException {
                if (texto == null) {
                    texto = "";
                }
                if (permitido != null && !texto.matches(permitido)) {
                    Toolkit.getDefaultToolkit().beep();
                    return;
                }
                int novoTamanho = fb.getDocument().getLength() - length + texto.length();
                if (novoTamanho > maximo) {
                    Toolkit.getDefaultToolkit().beep();
                    return;
                }
                super.replace(fb, offset, length, texto, attrs);
            }
        });
    }
}
