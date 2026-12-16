package br.com.cana.view;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;

import br.com.cana.model.MesContribuicao;
import br.com.cana.model.Temporada;
import br.com.cana.util.ImagemUtil;
import br.com.cana.util.MoedaUtil;
import br.com.cana.util.WhatsAppUtil;
import br.com.cana.util.FormatadorUtil;
import br.com.cana.service.ApiClient;
import br.com.cana.service.MensalidadeService;
import br.com.cana.service.TemporadaService;
import com.google.gson.reflect.TypeToken;

public class ContribuicaoView extends JFrame {

    private static final long serialVersionUID = 1L;

    // --- PADRÃO VISUAL GESTOR CANA ---
    private final Color COR_FUNDO = new Color(0xE9E4E4);
    private final Color COR_CARD = Color.WHITE;
    private final Color COR_BORDA = new Color(0xD1CCCC);
    private final Font FONTE_TITULO = new Font("Segoe UI", Font.BOLD, 22);
    private final Font FONTE_LABEL = new Font("Segoe UI", Font.BOLD, 11);
    private final Color COR_LINHA_TABELA = new Color(225, 222, 222); // Cor da grade antiga

    // Tamanho da fonte dos apelidos na matriz. Os campos de filtro, o botão e o seletor
    // usam o MESMO tamanho (ver fonteNoTamanhoDaTabela).
    private static final float TAMANHO_FONTE_TABELA = 13f;
    private static final String[] MESES_ABREVIADOS = {"jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set",
            "out", "nov", "dez"};
    private static final Font FONTE_TABELA = new Font("Segoe UI", Font.PLAIN, (int) TAMANHO_FONTE_TABELA);
    private static final int ALTURA_CAMPO = 30;

    // --- Identificação visual de D.M e desconto (RF28, RN21) ---
    // Fonte lógica "Dialog": tem fallback para símbolos (o ✔ não existe na Segoe UI)
    private static final Font FONTE_CELULA = new Font(Font.DIALOG, Font.BOLD, 11);
    private static final Color COR_DM_TEXTO = new Color(0x5E35B1);
    private static final Color COR_DM_FUNDO = new Color(0xEDE7F6);
    private static final Color COR_DESC_INTEGRAL_TEXTO = new Color(0x1B5E20);
    private static final Color COR_DESC_INTEGRAL_FUNDO = new Color(0xE8F5E9);
    private static final Color COR_DESC_PENDENTE_TEXTO = new Color(0xB35C00);
    private static final Color COR_DESC_PAGO_TEXTO = new Color(0x2E7D32);

    private static final int LARGURA_MES = 72;
    // Largura fixa da coluna Jogador: nome maior é cortado com "…" e nunca espreme os meses
    private static final int LARGURA_JOGADOR = 280;
    private static final int MARGEM_ESQ_JOGADOR = 8;
    private static final int MARGEM_DIR_JOGADOR = 6;

    private JTextField txtBusca;
    // Mensalidade vigente (somente leitura): vem de GET /mensalidade/vigente; o reajuste é no Menu Financeiro
    private JLabel lblMensalidade;
    private JComboBox<Temporada> cbAno;
    private JButton btnGerar, btnInadimplentes;
    private JRadioButton rbApelido, rbNome;
    private JTable table;
    private DefaultTableModel model;

    private final List<Integer> idsJogadores = new ArrayList<>();
    // Última resposta da API, para trocar Apelido/Nome sem nova consulta
    private List<MesContribuicao.Linha> linhasCarregadas = new ArrayList<>();

    public ContribuicaoView() {

        configurarJanela();
        inicializarComponentes();
        configurarEventos();
        ImagemUtil.configurarIcone(this);
        carregarDadosContribuicao();

        // Recarrega ao voltar de outra janela do sistema (ex.: excluiu/cadastrou um
        // jogador com esta tela aberta). Diálogos da própria tela são ignorados para
        // não recarregar a cada JOptionPane fechado.
        addWindowFocusListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowGainedFocus(java.awt.event.WindowEvent e) {
                Window origem = e.getOppositeWindow();
                if (origem != null && origem.getOwner() != ContribuicaoView.this) {
                    carregarDadosContribuicao();
                }
            }
        });
    }

    private void configurarJanela() {
        setTitle("Gestor CANA - Controle Financeiro");
        setSize(1240, 750);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(COR_FUNDO);
    }

    private void inicializarComponentes() {
        // CORREÇÃO: Gap vertical mudou de 15 para 16 (múltiplo de 4)
        setLayout(new BorderLayout(0, 16));

        // CORREÇÃO: Margem da tela mudou de 25 para 24 (múltiplo de 4)
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(24, 24, 24, 24));

        // --- CABEÇALHO ---
        JLabel lblTitulo = new JLabel("Controle de Contribuições");
        lblTitulo.setFont(FONTE_TITULO);
        lblTitulo.setForeground(new Color(50, 50, 50));
        add(lblTitulo, BorderLayout.NORTH);

        // --- CONTAINER CENTRAL ---
        JPanel pnlCentro = new JPanel(new BorderLayout(0, 20)); // 20 é múltiplo de 4, ok!
        pnlCentro.setOpaque(false);

        // --- PAINEL DE FILTROS ---
        JPanel pnlFiltros = new JPanel(new GridBagLayout());
        pnlFiltros.setBackground(COR_CARD);

        // CORREÇÃO: Margem interna do card mudou de 15 para 16 (múltiplo de 4)
        pnlFiltros.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(COR_BORDA, 1),
                new EmptyBorder(16, 16, 16, 16)));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 8, 4, 8); // 4 e 8 são múltiplos de 4, ok!
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Labels
        gbc.gridy = 0;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.gridx = 0;
        gbc.weightx = 1.0;
        pnlFiltros.add(criarLabel("BUSCAR JOGADOR"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 0;
        pnlFiltros.add(criarLabel("ANO"), gbc);
        gbc.gridx = 2;
        pnlFiltros.add(criarLabel("MENSALIDADE VIGENTE"), gbc);

        // Campos compactos
        gbc.gridy = 1;
        gbc.gridx = 0;
        txtBusca = new JTextField();
        fonteNoTamanhoDaTabela(txtBusca);
        txtBusca.setPreferredSize(new Dimension(150, ALTURA_CAMPO));
        txtBusca.setToolTipText("Busca pelo apelido e pelo nome");
        pnlFiltros.add(txtBusca, gbc);

        // Temporadas da API (a vigente selecionada, nunca o ano do relógio) + o ano seguinte.
        // Ano encerrado continua aceitando pagamento, estorno, desconto e D.M.
        gbc.gridx = 1;
        cbAno = new JComboBox<>();
        fonteNoTamanhoDaTabela(cbAno);
        cbAno.setPreferredSize(new Dimension(150, ALTURA_CAMPO));
        try {
            TemporadaService.preencherComboContribuicoes(cbAno);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar as temporadas da API: " + ex.getMessage(),
                    "Erro de Conexão", JOptionPane.ERROR_MESSAGE);
        }
        pnlFiltros.add(cbAno, gbc);

        gbc.gridx = 2;
        lblMensalidade = new JLabel("—");
        fonteNoTamanhoDaTabela(lblMensalidade);
        lblMensalidade.setPreferredSize(new Dimension(190, ALTURA_CAMPO));
        lblMensalidade.setToolTipText("Valor usado ao gerar o lote. Para mudar: Menu Financeiro → Reajustar mensalidade.");
        pnlFiltros.add(lblMensalidade, gbc);

        // Botões alinhados à direita
        JPanel pnlAcoes = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        pnlAcoes.setOpaque(false);
        btnGerar = new JButton("⚙️ Gerar Lote");
        fonteNoTamanhoDaTabela(btnGerar);
        btnGerar.setPreferredSize(new Dimension(150, ALTURA_CAMPO));
        pnlAcoes.add(btnGerar);

        // Relatório de quem deve, quais meses e quanto (DialogInadimplentesView)
        btnInadimplentes = new JButton("Inadimplentes");
        fonteNoTamanhoDaTabela(btnInadimplentes);
        btnInadimplentes.setFocusable(false);
        btnInadimplentes.setToolTipText("Quem deve, quais meses e quanto (só meses já vencidos)");
        // Largura do texto inteiro, com folga para a escala de tela do Windows (nunca menos que o Gerar Lote)
        int larguraInadimplentes = TelaCaixaView.tamanhoComFolga(btnInadimplentes, btnInadimplentes.getText(),
                btnInadimplentes.getPreferredSize()).width;
        btnInadimplentes.setPreferredSize(new Dimension(Math.max(150, larguraInadimplentes), ALTURA_CAMPO));
        pnlAcoes.add(btnInadimplentes);

        gbc.gridy = 1;
        gbc.gridx = 3;
        gbc.weightx = 0;
        pnlFiltros.add(pnlAcoes, gbc);

        pnlCentro.add(pnlFiltros, BorderLayout.NORTH);

        // --- TABELA (com o seletor Apelido/Nome logo acima) ---
        configurarTabela();
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(COR_BORDA));
        scroll.getViewport().setBackground(Color.WHITE);

        JPanel pnlTabela = new JPanel(new BorderLayout(0, 8));
        pnlTabela.setOpaque(false);
        pnlTabela.add(criarSeletorExibicao(), BorderLayout.NORTH);
        pnlTabela.add(scroll, BorderLayout.CENTER);
        pnlCentro.add(pnlTabela, BorderLayout.CENTER);

        JLabel lblDica = new JLabel("Clique no mês para pagar, ver o recibo ou estornar. "
                + "Botão direito: D.M e desconto.");
        lblDica.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblDica.setForeground(new Color(110, 110, 110));
        pnlCentro.add(lblDica, BorderLayout.SOUTH);

        add(pnlCentro, BorderLayout.CENTER);
    }

    /** "Exibir: (•) Apelido ( ) Nome". Padrão: Apelido. A escolha não é guardada entre aberturas. */
    private JPanel criarSeletorExibicao() {
        JPanel pnl = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        pnl.setOpaque(false);

        JLabel lbl = new JLabel("Exibir:");
        fonteNoTamanhoDaTabela(lbl);
        pnl.add(lbl);

        rbApelido = new JRadioButton("Apelido", true);
        rbNome = new JRadioButton("Nome");
        ButtonGroup grupo = new ButtonGroup();
        for (JRadioButton rb : new JRadioButton[] { rbApelido, rbNome }) {
            fonteNoTamanhoDaTabela(rb);
            rb.setOpaque(false);
            rb.setFocusPainted(false);
            rb.addActionListener(e -> preencherTabela());
            grupo.add(rb);
            pnl.add(rb);
        }
        return pnl;
    }

    private boolean exibindoNome() {
        return rbNome != null && rbNome.isSelected();
    }

    /** Texto da coluna Jogador conforme o seletor. */
    private String textoExibido(MesContribuicao.Linha l) {
        return exibindoNome() ? l.nomeOuApelido() : l.apelidoOuNome();
    }

    /** O outro valor, mostrado no tooltip (exibindo o apelido, mostra o nome, e vice-versa). */
    private String textoAlternativo(MesContribuicao.Linha l) {
        boolean semApelido = l.apelido == null || l.apelido.isBlank();
        if (exibindoNome()) {
            return semApelido ? "(sem apelido cadastrado)" : l.apelidoOuNome();
        }
        return l.nomeOuApelido() + (semApelido ? " (sem apelido cadastrado)" : "");
    }

    /**
     * Mesmo tamanho da fonte dos apelidos na matriz, mantendo a família da fonte do componente
     * (a do botão tem o símbolo ⚙️, que a Segoe UI não tem).
     */
    private static void fonteNoTamanhoDaTabela(JComponent c) {
        c.setFont(c.getFont().deriveFont(TAMANHO_FONTE_TABELA));
    }

    /**
     * Corta o texto com "…" no fim para caber na largura (em pixels).
     * Devolve o próprio texto se ele já couber.
     */
    static String cortarComReticencias(String texto, FontMetrics fm, int largura) {
        if (texto == null || fm.stringWidth(texto) <= largura) {
            return texto;
        }
        String reticencias = "…";
        int disponivel = largura - fm.stringWidth(reticencias);
        int fim = texto.length();
        while (fim > 0 && fm.stringWidth(texto.substring(0, fim)) > disponivel) {
            fim--;
        }
        return texto.substring(0, fim).stripTrailing() + reticencias;
    }

    private static String escaparHtml(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private JLabel criarLabel(String texto) {
        JLabel l = new JLabel(texto);
        l.setFont(FONTE_LABEL);
        l.setForeground(new Color(120, 120, 120));
        return l;
    }

    private void configurarTabela() {
        String[] cols = { "Nome do Jogador", "Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out",
                "Nov", "Dez" };

        // Coluna 0 guarda a Linha (apelido e nome); cada célula de mês guarda o
        // MesContribuicao vindo da API (null = cobrança não gerada)
        model = new DefaultTableModel(cols, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public Class<?> getColumnClass(int c) {
                return c == 0 ? MesContribuicao.Linha.class : MesContribuicao.class;
            }

            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };

        table = new JTable(model);
        table.setFocusable(false);
        table.setRequestFocusEnabled(false);

        // 🛠️ CORREÇÃO DE OURO: Zeramos o espaçamento nativo para a célula manter a
        // altura perfeita de 36px
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setShowGrid(false);
        table.setShowHorizontalLines(false); // Desativado o nativo (vamos desenhar via Border)
        table.setShowVerticalLines(false);

        table.setRowHeight(36); // 36 é múltiplo de 4, perfeito!
        table.setSelectionBackground(new Color(230, 240, 255));
        table.setFont(FONTE_TABELA);

        // Larguras fixas: sem redimensionar automaticamente, um nome longo nunca espreme
        // os meses (se a janela ficar estreita, aparece a barra de rolagem horizontal).
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.getTableHeader().setResizingAllowed(false);
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(0).setMinWidth(LARGURA_JOGADOR);
        table.getColumnModel().getColumn(0).setMaxWidth(LARGURA_JOGADOR);
        table.getColumnModel().getColumn(0).setPreferredWidth(LARGURA_JOGADOR);
        for (int i = 1; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setMinWidth(LARGURA_MES);
            table.getColumnModel().getColumn(i).setMaxWidth(LARGURA_MES);
            table.getColumnModel().getColumn(i).setPreferredWidth(LARGURA_MES);
        }

        // Centralizar cabeçalhos dos meses
        for (int i = 1; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setHeaderRenderer(new DefaultTableCellRenderer() {
                private static final long serialVersionUID = 1L;

                @Override
                public Component getTableCellRendererComponent(JTable t, Object v, boolean isS, boolean hasF, int r,
                        int c) {
                    super.getTableCellRendererComponent(t, v, isS, hasF, r, c);
                    setHorizontalAlignment(JLabel.CENTER);
                    setBorder(UIManager.getBorder("TableHeader.cellBorder"));
                    return this;
                }
            });
        }

        // Renderer do Jogador: apelido ou nome (seletor), cortado com "…" se não couber.
        // Tooltip: o outro valor e, se cortado, o texto completo.
        table.getColumnModel().getColumn(0).setCellRenderer(new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;
            private String textoCompleto = "";

            // O corte final é refeito na pintura, com as métricas do Graphics que vai desenhar
            // (tela, HiDPI ou impressão), para o "…" nunca ser trocado por um corte seco.
            @Override
            protected void paintComponent(Graphics g) {
                Insets in = getInsets();
                setText(cortarComReticencias(textoCompleto, g.getFontMetrics(getFont()),
                        getWidth() - in.left - in.right));
                super.paintComponent(g);
            }

            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean isS, boolean hasF, int r,
                    int c) {
                MesContribuicao.Linha linha = (v instanceof MesContribuicao.Linha l) ? l : null;
                String completo = linha != null ? textoExibido(linha) : "";
                textoCompleto = completo;
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, completo, isS, hasF, r, c);
                l.setFont(FONTE_TABELA);
                l.setForeground(new Color(0, 102, 204));
                l.setBackground(isS ? t.getSelectionBackground() : Color.WHITE);

                // 🛠️ CORREÇÃO: Adicionada a linha divisória inferior via borda controlada por
                // pixel fixo
                l.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, COR_LINHA_TABELA),
                        BorderFactory.createEmptyBorder(0, MARGEM_ESQ_JOGADOR, 0, MARGEM_DIR_JOGADOR)));

                int largura = t.getColumnModel().getColumn(c).getWidth() - MARGEM_ESQ_JOGADOR - MARGEM_DIR_JOGADOR;
                String cortado = cortarComReticencias(completo, l.getFontMetrics(FONTE_TABELA), largura);
                l.setText(cortado);

                if (linha == null) {
                    l.setToolTipText(null);
                } else {
                    String rotuloExibido = exibindoNome() ? "Nome" : "Apelido";
                    String rotuloOutro = exibindoNome() ? "Apelido" : "Nome";
                    StringBuilder dica = new StringBuilder("<html>");
                    if (!cortado.equals(completo)) {
                        dica.append(rotuloExibido).append(": ").append(escaparHtml(completo)).append("<br>");
                    }
                    dica.append(rotuloOutro).append(": ").append(escaparHtml(textoAlternativo(linha))).append("</html>");
                    l.setToolTipText(dica.toString());
                }
                return l;
            }
        });

        table.setDefaultRenderer(MesContribuicao.class, new MesRenderer());
    }

    /**
     * Célula do mês:
     * - pendente / pago sem desconto: o checkbox de sempre;
     * - D.M: "D.M" em roxo;
     * - desconto de 100%: "Desc. 100%" em verde;
     * - desconto parcial: o valor devido (laranja se pendente, verde com ✔ se pago).
     * O tooltip explica a situação e o desconto.
     */
    private class MesRenderer implements TableCellRenderer {
        private final JCheckBox check = new JCheckBox();
        private final JLabel rotulo = new JLabel();

        MesRenderer() {
            check.setHorizontalAlignment(SwingConstants.CENTER);
            // Aplicando as travas visuais anti-bug do Windows
            check.setFocusPainted(false);
            check.setOpaque(true);
            check.setMargin(new Insets(0, 0, 0, 0));
            // 🛠️ CORREÇÃO: Em vez de tirar a borda, usamos ela para desenhar a linha cinza
            // inferior da tabela
            check.setBorderPainted(true);
            check.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, COR_LINHA_TABELA));

            rotulo.setHorizontalAlignment(SwingConstants.CENTER);
            rotulo.setOpaque(true);
            rotulo.setFont(FONTE_CELULA);
            rotulo.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, COR_LINHA_TABELA));
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean isS, boolean hasF, int r, int c) {
            MesContribuicao m = (v instanceof MesContribuicao mc) ? mc : null;
            Color fundoPadrao = isS ? t.getSelectionBackground() : Color.WHITE;

            if (m != null && m.isDm()) {
                return rotulo("D.M", COR_DM_TEXTO, isS ? fundoPadrao : COR_DM_FUNDO,
                        "D.M: dispensa de mensalidade (sem cobrança)"
                                + (m.temDesconto() ? ". Desconto guardado: " + MoedaUtil.formatar(m.getDesconto()) : ""));
            }
            if (m != null && m.isDescontoIntegral()) {
                return rotulo("Desc. 100%", COR_DESC_INTEGRAL_TEXTO, isS ? fundoPadrao : COR_DESC_INTEGRAL_FUNDO,
                        "Desconto de " + MoedaUtil.formatar(m.getDesconto()) + " (100%): sem cobrança"
                                + (m.isPago() ? ". Quitado." : ". Pendente com R$ 0,00 a pagar."));
            }
            if (m != null && m.temDesconto()) {
                String desc = "Desconto de " + MoedaUtil.formatar(m.getDesconto());
                if (m.isPago()) {
                    return rotulo("✔ " + MoedaUtil.formatar(m.getValor()), COR_DESC_PAGO_TEXTO, fundoPadrao,
                            "Pago " + MoedaUtil.formatar(m.getValor()) + ". " + desc);
                }
                return rotulo(MoedaUtil.formatar(m.getValorDevido()), COR_DESC_PENDENTE_TEXTO, fundoPadrao,
                        desc + ". A pagar: " + MoedaUtil.formatar(m.getValorDevido()));
            }

            check.setSelected(m != null && m.isPago());
            check.setBackground(fundoPadrao);
            check.setToolTipText(m == null ? "Cobrança não gerada para este mês" : null);
            return check;
        }

        private JLabel rotulo(String texto, Color cor, Color fundo, String dica) {
            rotulo.setText(texto);
            rotulo.setForeground(cor);
            rotulo.setBackground(fundo);
            rotulo.setToolTipText(dica);
            return rotulo;
        }
    }

    private void configurarEventos() {
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                int row = table.rowAtPoint(e.getPoint());
                int col = table.columnAtPoint(e.getPoint());
                if (row >= 0 && col > 0) {
                    efetuarBaixa(row, col);
                }
            }

            // O gatilho do menu é no pressed (Linux/macOS) ou no released (Windows)
            @Override
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    abrirMenuMes(e);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    abrirMenuMes(e);
                }
            }
        });

        txtBusca.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                carregarDadosContribuicao();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                carregarDadosContribuicao();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                carregarDadosContribuicao();
            }
        });

        cbAno.addActionListener(e -> {
            atualizarMensalidadeVigente();
            carregarDadosContribuicao();
        });
        atualizarMensalidadeVigente();
        btnGerar.addActionListener(e -> acionarGeracaoLote());
        btnInadimplentes.addActionListener(e -> new DialogInadimplentesView(this).setVisible(true));
    }

    /**
     * Rótulo "R$ 50,00 desde jan/2026": a mensalidade vigente no ano escolhido (no ano atual, a do
     * mês corrente; em ano passado, a de dezembro; em ano futuro, a de janeiro).
     */
    private void atualizarMensalidadeVigente() {
        Integer ano = anoSelecionado();
        if (ano == null) {
            lblMensalidade.setText("—");
            return;
        }
        java.time.LocalDate hoje = java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo"));
        int mes = ano == hoje.getYear() ? hoje.getMonthValue() : (ano < hoje.getYear() ? 12 : 1);
        try {
            br.com.cana.model.ReajusteMensalidade.Vigente v = MensalidadeService.vigente(ano, mes);
            lblMensalidade.setText(v == null
                    ? "sem valor cadastrado"
                    : MoedaUtil.formatar(v.getValor()) + " desde "
                            + MESES_ABREVIADOS[v.getMesInicio() - 1] + "/" + v.getAnoInicio());
        } catch (Exception ex) {
            lblMensalidade.setText("indisponível");
        }
    }

    /** Ano escolhido no filtro, ou null se a API não devolveu nenhuma temporada. */
    private Integer anoSelecionado() {
        Temporada t = (Temporada) cbAno.getSelectedItem();
        return t != null ? t.getAno() : null;
    }

    private void carregarDadosContribuicao() {
        linhasCarregadas = new ArrayList<>();
        preencherTabela();

        Integer ano = anoSelecionado();
        if (ano == null) {
            return; // Sem temporadas (API fora do ar): o erro já foi mostrado ao abrir a tela
        }

        try {
            String busca = txtBusca.getText().trim();

            // Matriz detalhada: situação (PENDENTE/PAGO/DM), desconto e valores de cada mês.
            // Os avulsos já vêm de fora (RN23).
            String buscaEncoded = java.net.URLEncoder.encode(busca, java.nio.charset.StandardCharsets.UTF_8);
            String json = ApiClient.getOuFalha("/contribuicoes/detalhada?ano=" + ano + "&busca=" + buscaEncoded);

            java.lang.reflect.Type type = new TypeToken<List<MesContribuicao.Linha>>() {
            }.getType();
            List<MesContribuicao.Linha> dados = ApiClient.GSON.fromJson(json, type);
            linhasCarregadas = dados != null ? dados : new ArrayList<>();
            preencherTabela();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar dados da API: " + ex.getMessage(), "Erro de Conexão",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Monta a matriz a partir da última resposta, em ordem alfabética do texto exibido (apelido ou nome). */
    private void preencherTabela() {
        model.setRowCount(0);
        idsJogadores.clear();

        List<MesContribuicao.Linha> ordenadas = new ArrayList<>(linhasCarregadas);
        ordenadas.sort((a, b) -> textoExibido(a).compareToIgnoreCase(textoExibido(b)));

        for (MesContribuicao.Linha linha : ordenadas) {
            idsJogadores.add(linha.jogadorId != null ? linha.jogadorId : 0);

            Object[] linhaTabela = new Object[13];
            linhaTabela[0] = linha;
            for (int i = 0; i < 12; i++) {
                linhaTabela[i + 1] = (linha.meses != null && i < linha.meses.size()) ? linha.meses.get(i) : null;
            }
            model.addRow(linhaTabela);
        }
    }

    /** Nome do jogador da linha, como está exibido (para as mensagens). */
    private String nomeNaLinha(int row) {
        Object v = model.getValueAt(row, 0);
        return (v instanceof MesContribuicao.Linha l) ? textoExibido(l) : String.valueOf(v);
    }

    private MesContribuicao mesNaCelula(int row, int col) {
        Object v = model.getValueAt(row, col);
        return (v instanceof MesContribuicao m) ? m : null;
    }

    private void efetuarBaixa(int row, int col) {
        if (row >= idsJogadores.size())
            return;

        int idJogadorReal = idsJogadores.get(row);
        String nome = nomeNaLinha(row);

        try {
            int ano = anoSelecionado();
            String ref = FormatadorUtil.formatarReferencia(col, ano);

            MesContribuicao mes = mesNaCelula(row, col);

            if (mes != null && mes.isDm()) {
                EstiloDespesa.mensagem(this,
                        "O mês de " + ref + " está em D.M para " + nome + " (sem cobrança).\n"
                                + "Para cobrar este mês, use o botão direito → Remover D.M.",
                        "Mês em D.M", JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            boolean jaPago = mes != null && mes.isPago();

            if (jaPago) {
                String[] opcoes = { "📄 Gerar Recibo", "❌ Estornar Pagamento", "↩️ Voltar" };
                int escolha = JOptionPane.showOptionDialog(this,
                        "O mês de " + ref + " já está PAGO para " + nome + ".\nO que deseja fazer?",
                        "Opções de Contribuição",
                        JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                        null, opcoes, opcoes[0]);

                if (escolha == 0) {
                    mostrarRecibo(idJogadorReal, col, ano, "📄 Recibo para WhatsApp");
                } else if (escolha == 1) {
                    String avisoDesconto = mes.temDesconto()
                            ? "\nO desconto de " + MoedaUtil.formatar(mes.getDesconto()) + " será mantido."
                            : "";
                    int confirmEstorno = JOptionPane.showConfirmDialog(this,
                            "Atenção! Deseja realmente ESTORNAR o pagamento de " + ref + " para " + nome + "?"
                                    + avisoDesconto,
                            "Confirmar Estorno", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);

                    if (confirmEstorno == JOptionPane.YES_OPTION) {
                        try {
                            // O estorno volta o mês para PENDENTE (a cobrança não é apagada)
                            ApiClient.delete(
                                    "/contribuicoes?jogadorId=" + idJogadorReal + "&mes=" + col + "&ano=" + ano);

                            carregarDadosContribuicao();
                            JOptionPane.showMessageDialog(this, "Pagamento estornado com sucesso!", "Sucesso",
                                    JOptionPane.INFORMATION_MESSAGE);

                        } catch (Exception ex) {
                            JOptionPane.showMessageDialog(this, "Erro ao estornar pagamento na API: " + ex.getMessage(),
                                    "Erro",
                                    JOptionPane.ERROR_MESSAGE);
                        }
                    }
                }
            } else {
                // Com a cobrança gerada, a API grava o valor devido (mensalidade - desconto)
                String valorTexto = mes != null
                        ? MoedaUtil.formatar(mes.getValorDevido())
                                + (mes.temDesconto() ? " (desconto de " + MoedaUtil.formatar(mes.getDesconto()) + ")" : "")
                        : "mês sem cobrança gerada (gere o lote antes)";
                int confirm = JOptionPane.showConfirmDialog(this,
                        "Deseja confirmar o pagamento de " + ref + " para " + nome + "?\nValor: " + valorTexto,
                        "Confirmação de Pagamento", JOptionPane.YES_NO_OPTION);

                if (confirm == JOptionPane.YES_OPTION) {
                    try {
                        java.util.Map<String, Object> payloadMap = new java.util.HashMap<>();
                        payloadMap.put("jogadorId", idJogadorReal);
                        payloadMap.put("mes", col);
                        payloadMap.put("ano", ano);
                        String payload = ApiClient.GSON.toJson(payloadMap);
                        String resultado = ApiClient.postOuFalha("/contribuicoes", payload);

                        if (resultado != null && (resultado.contains("OK") || resultado.trim().isEmpty())) {
                            carregarDadosContribuicao();

                            int querRecibo = JOptionPane.showConfirmDialog(this,
                                    "Pagamento registrado com sucesso!\nDeseja abrir o WhatsApp Web para enviar o recibo?",
                                    "Emitir Recibo", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);

                            if (querRecibo == JOptionPane.YES_OPTION) {
                                mostrarRecibo(idJogadorReal, col, ano, "📄 Recibo Gerado");
                            }
                        } else {
                            JOptionPane.showMessageDialog(this, "Erro ao registrar: " + resultado, "Erro",
                                    JOptionPane.ERROR_MESSAGE);
                        }
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(this, "Erro ao registrar pagamento na API: " + ex.getMessage(),
                                "Erro",
                                JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Verifique o Valor digitado.", "Erro de Dados",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void mostrarRecibo(int idJogador, int mes, int ano, String titulo) {
        try {
            String textoRecibo = ApiClient.get(
                    "/contribuicoes/recibo?jogadorId=" + idJogador + "&mes=" + mes + "&ano=" + ano);

            if (textoRecibo != null && textoRecibo.startsWith("\"") && textoRecibo.endsWith("\"")) {
                textoRecibo = textoRecibo.substring(1, textoRecibo.length() - 1);
            }

            JTextArea txtRecibo = new JTextArea(textoRecibo);
            txtRecibo.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            txtRecibo.setEditable(false);
            txtRecibo.setBackground(UIManager.getColor("Panel.background"));
            txtRecibo.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

            JOptionPane.showMessageDialog(this, new JScrollPane(txtRecibo), titulo,
                    JOptionPane.INFORMATION_MESSAGE);

            WhatsAppUtil.enviarMensagem(textoRecibo);

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao obter recibo da API: " + ex.getMessage(),
                    "Erro de Conexão", JOptionPane.ERROR_MESSAGE);
        }
    }

    // --- MENU DO BOTÃO DIREITO: D.M E DESCONTO (RF28, RN20, RN21) ---

    private void abrirMenuMes(MouseEvent e) {
        int row = table.rowAtPoint(e.getPoint());
        int col = table.columnAtPoint(e.getPoint());
        if (row < 0 || col < 1 || row >= idsJogadores.size()) {
            return;
        }
        table.setRowSelectionInterval(row, row);

        MesContribuicao mes = mesNaCelula(row, col);
        boolean pendente = mes != null && mes.isPendente();
        boolean emDm = mes != null && mes.isDm();
        boolean temDesconto = mes != null && mes.temDesconto();

        JPopupMenu menu = new JPopupMenu();
        if (mes == null) {
            menu.add(itemInformativo("Mês sem cobrança: gere o lote do ano"));
            menu.addSeparator();
        } else if (mes.isPago()) {
            menu.add(itemInformativo("Mês pago: estorne o pagamento para alterar"));
            menu.addSeparator();
        }

        menu.add(item("Marcar como D.M", pendente, () -> marcarDm(row, col)));
        menu.add(item("Remover D.M", emDm, () -> removerDm(row, col)));
        menu.addSeparator();
        menu.add(item("Aplicar desconto", pendente && !temDesconto, () -> editarDesconto(row, col, false)));
        menu.add(item("Alterar desconto", pendente && temDesconto, () -> editarDesconto(row, col, true)));
        menu.add(item("Remover desconto", pendente && temDesconto, () -> removerDesconto(row, col)));

        menu.show(table, e.getX(), e.getY());
    }

    private JMenuItem item(String texto, boolean habilitado, Runnable acao) {
        JMenuItem item = new JMenuItem(texto);
        item.setFont(EstiloDespesa.FONTE);
        item.setEnabled(habilitado);
        item.addActionListener(ev -> acao.run());
        return item;
    }

    private JMenuItem itemInformativo(String texto) {
        JMenuItem item = new JMenuItem(texto);
        item.setFont(new Font("SansSerif", Font.ITALIC, 12));
        item.setEnabled(false);
        return item;
    }

    private String parametrosMes(int row, int col) {
        return "jogadorId=" + idsJogadores.get(row) + "&mes=" + col + "&ano=" + anoSelecionado();
    }

    private String corpoMes(int row, int col, BigDecimal desconto) {
        java.util.Map<String, Object> corpo = new java.util.HashMap<>();
        corpo.put("jogadorId", idsJogadores.get(row));
        corpo.put("mes", col);
        corpo.put("ano", anoSelecionado());
        if (desconto != null) {
            corpo.put("desconto", desconto);
        }
        return ApiClient.GSON.toJson(corpo);
    }

    private String descricaoMes(int row, int col) {
        return FormatadorUtil.formatarReferencia(col, anoSelecionado())
                + " de " + nomeNaLinha(row);
    }

    private void marcarDm(int row, int col) {
        MesContribuicao mes = mesNaCelula(row, col);
        String aviso = mes != null && mes.temDesconto()
                ? "\nO desconto de " + MoedaUtil.formatar(mes.getDesconto()) + " fica guardado e volta a valer ao remover o D.M."
                : "";
        int ok = EstiloDespesa.confirmar(this,
                "Marcar " + descricaoMes(row, col) + " como D.M?\n"
                        + "O mês fica sem cobrança (R$ 0,00) e não conta como dívida." + aviso,
                "Marcar como D.M", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) {
            return;
        }
        executarAcao(() -> ApiClient.putOuFalha("/contribuicoes/dm", corpoMes(row, col, null)),
                "Mês marcado como D.M.");
    }

    private void removerDm(int row, int col) {
        int ok = EstiloDespesa.confirmar(this,
                "Remover o D.M de " + descricaoMes(row, col) + "?\nO mês volta a ficar PENDENTE.",
                "Remover D.M", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) {
            return;
        }
        executarAcao(() -> ApiClient.delete("/contribuicoes/dm?" + parametrosMes(row, col)),
                "D.M removido. O mês voltou a ficar pendente.");
    }

    private void removerDesconto(int row, int col) {
        MesContribuicao mes = mesNaCelula(row, col);
        int ok = EstiloDespesa.confirmar(this,
                "Remover o desconto de " + MoedaUtil.formatar(mes.getDesconto()) + " de " + descricaoMes(row, col) + "?",
                "Remover desconto", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) {
            return;
        }
        executarAcao(() -> ApiClient.delete("/contribuicoes/desconto?" + parametrosMes(row, col)),
                "Desconto removido.");
    }

    /** Pede o valor do desconto (fonte 12), valida 0 <= desconto <= mensalidade e envia. */
    private void editarDesconto(int row, int col, boolean alterar) {
        MesContribuicao mes = mesNaCelula(row, col);
        if (mes == null) {
            return;
        }
        BigDecimal mensalidade = mes.getMensalidade();
        String titulo = alterar ? "Alterar desconto" : "Aplicar desconto";

        JTextField campo = new JTextField(alterar ? MoedaUtil.formatarSemSimbolo(mes.getDesconto()) : "", 10);
        JPanel painel = new JPanel(new GridLayout(0, 1, 0, 4));
        painel.add(new JLabel(descricaoMes(row, col)));
        painel.add(new JLabel("Mensalidade: " + MoedaUtil.formatar(mensalidade)));
        painel.add(new JLabel("Valor do desconto (R$):"));
        painel.add(campo);
        EstiloDespesa.aplicar(painel);

        while (true) {
            JOptionPane opcoes = new JOptionPane(painel, JOptionPane.QUESTION_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
            EstiloDespesa.aplicar(opcoes);
            JDialog dialogo = opcoes.createDialog(this, titulo);
            dialogo.addWindowFocusListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowGainedFocus(java.awt.event.WindowEvent e) {
                    campo.requestFocusInWindow();
                    campo.selectAll();
                }
            });
            dialogo.pack();
            dialogo.setVisible(true);
            dialogo.dispose();
            Object escolha = opcoes.getValue();
            if (!(escolha instanceof Integer i) || i != JOptionPane.OK_OPTION) {
                return;
            }

            String erro = null;
            BigDecimal desconto = null;
            String texto = campo.getText().trim();
            if (texto.startsWith("-")) {
                erro = "O desconto não pode ser negativo.";
            } else {
                try {
                    desconto = MoedaUtil.ler(texto);
                    if (desconto == null) {
                        erro = "Informe o valor do desconto.";
                    } else if (desconto.compareTo(mensalidade) > 0) {
                        erro = "O desconto não pode ser maior que a mensalidade (" + MoedaUtil.formatar(mensalidade) + ").";
                    }
                } catch (IllegalArgumentException ex) {
                    erro = ex.getMessage();
                }
            }
            if (erro != null) {
                EstiloDespesa.mensagem(this, erro, titulo, JOptionPane.WARNING_MESSAGE);
                continue;
            }

            if (desconto.compareTo(mensalidade) == 0) {
                int ok = EstiloDespesa.confirmar(this,
                        "Desconto de 100% (" + MoedaUtil.formatar(desconto) + ").\n"
                                + "O mês fica quitado automaticamente (R$ 0,00) e aparece como \"Desc. 100%\".\n"
                                + "Confirmar?",
                        titulo, JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                if (ok != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            final BigDecimal valorFinal = desconto;
            executarAcao(() -> ApiClient.putOuFalha("/contribuicoes/desconto", corpoMes(row, col, valorFinal)),
                    desconto.signum() == 0 ? "Desconto removido."
                            : "Desconto de " + MoedaUtil.formatar(desconto) + " aplicado. A pagar: "
                                    + MoedaUtil.formatar(mensalidade.subtract(desconto)) + ".");
            return;
        }
    }

    @FunctionalInterface
    private interface ChamadaApi {
        void executar() throws Exception;
    }

    /** Chama a API, recarrega a matriz e mostra o resultado (ou a mensagem de recusa da API: 400, 404, 409, 401). */
    private void executarAcao(ChamadaApi chamada, String mensagemSucesso) {
        try {
            chamada.executar();
            carregarDadosContribuicao();
            EstiloDespesa.mensagem(this, mensagemSucesso, "Contribuições", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            carregarDadosContribuicao();
            EstiloDespesa.mensagem(this, ex.getMessage(), "Não foi possível concluir", JOptionPane.WARNING_MESSAGE);
        }
    }

    /** Lote do ano: a API usa a mensalidade vigente de cada mês (o valor não é mais escolhido aqui). */
    private void acionarGeracaoLote() {
        Integer ano = anoSelecionado();
        if (ano == null) {
            JOptionPane.showMessageDialog(this, "Nenhuma temporada carregada. Feche e abra esta tela de novo.", "Aviso",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
                "Deseja gerar as pendências de todas as mensalidades do ano de " + ano
                        + " para os jogadores ativos?\nCada mês usa a mensalidade vigente nele (atual: "
                        + lblMensalidade.getText() + ").",
                "Gerar Lote Anual", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            java.util.Map<String, Object> payloadLote = new java.util.HashMap<>();
            payloadLote.put("ano", ano);
            String payload = ApiClient.GSON.toJson(payloadLote);
            // postOuFalha: o 409 de mês sem valor de mensalidade cadastrado chega como erro, com a mensagem
            String resultado = ApiClient.postOuFalha("/contribuicoes/gerar-lote", payload);

            if (resultado != null && (resultado.contains("OK") || resultado.trim().isEmpty())) {
                JOptionPane.showMessageDialog(this, "Lote gerado com sucesso!", "Sucesso",
                        JOptionPane.INFORMATION_MESSAGE);
                carregarDadosContribuicao();
            } else {
                JOptionPane.showMessageDialog(this, "Falha ao gerar lote: " + resultado, "Aviso",
                        JOptionPane.WARNING_MESSAGE);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao gerar lote na API: " + ex.getMessage(), "Erro",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}
