package br.com.cana.view;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import br.com.cana.util.ImagemUtil;
import br.com.cana.model.Partida;
import br.com.cana.model.Temporada;
import br.com.cana.service.ApiClient;
import br.com.cana.service.TemporadaService;

/**
 * Projeto: Gestor de Partidas CANA
 * Tela de Histórico e Consulta de Partidas - ADS 2026
 * 
 * @author Guilherme Alves
 */
public class TelaConsultaPartidaView extends JFrame {

    private JTable tabela;
    private DefaultTableModel model;
    private JComboBox<Temporada> cbPeriodo;
    private JLabel lblSomenteLeitura;
    private ImagemUtil.BotaoGradienteCANA btnEditar, btnExcluir;

    // ⚽ CONTROLE DE DADOS
    private List<Partida> partidasCarregadas;

    public TelaConsultaPartidaView() {

        setTitle("CANA - Histórico de Partidas");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(800, 600);
        setLocationRelativeTo(null);
        getContentPane().setBackground(ImagemUtil.COR_FUNDO);
        ImagemUtil.configurarIcone(this);

        setLayout(new BorderLayout(15, 15)); // 15px de respiro entre as áreas
        ((JComponent) getContentPane()).setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20)); // Margem geral

        // --- TÍTULO E FILTRO (Região NORTE) ---
        JPanel painelTopo = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        painelTopo.setBackground(ImagemUtil.COR_FUNDO);

        JLabel lblFiltro = new JLabel("Selecione o período / Temporada:");
        lblFiltro.setFont(new Font("SansSerif", Font.BOLD, 14));
        painelTopo.add(lblFiltro);

        // Temporadas vindas da API; o combo guarda o próprio objeto Temporada.
        cbPeriodo = new JComboBox<>();
        cbPeriodo.setPreferredSize(new Dimension(250, 30));
        try {
            TemporadaService.preencherCombo(cbPeriodo);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar as temporadas da API: " + ex.getMessage(),
                    "Erro de Conexão", JOptionPane.ERROR_MESSAGE);
        }
        // Registrado depois de preencher, para não disparar antes da tabela existir.
        cbPeriodo.addActionListener(e -> carregarPartidasDoBanco());
        painelTopo.add(cbPeriodo);

        // Aviso discreto de temporada encerrada (RN02), logo abaixo do filtro
        lblSomenteLeitura = new JLabel(" ", SwingConstants.CENTER);
        lblSomenteLeitura.setFont(new Font("SansSerif", Font.ITALIC, 13));
        lblSomenteLeitura.setForeground(new Color(0x8A4B00));

        JPanel painelNorte = new JPanel(new BorderLayout(0, 6));
        painelNorte.setBackground(ImagemUtil.COR_FUNDO);
        painelNorte.add(painelTopo, BorderLayout.CENTER);
        painelNorte.add(lblSomenteLeitura, BorderLayout.SOUTH);
        add(painelNorte, BorderLayout.NORTH);

        // --- TABELA DE RESULTADOS (Região CENTRO) ---
        String[] colunas = { "Data", "Nome da Partida", "Placar Final" };
        model = new DefaultTableModel(colunas, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };

        tabela = new JTable(model);
        tabela.setRowHeight(30);
        tabela.setFont(new Font("SansSerif", Font.PLAIN, 14));
        tabela.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 14));
        tabela.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        tabela.setShowHorizontalLines(true);
        tabela.setShowVerticalLines(false);
        tabela.setGridColor(new Color(0xE0E0E0));
        tabela.setIntercellSpacing(new Dimension(0, 1));

        ((DefaultTableCellRenderer) tabela.getTableHeader().getDefaultRenderer())
                .setHorizontalAlignment(SwingConstants.CENTER);

        br.com.cana.util.ImagemUtil.TabelaLinhaLimpaRenderer centerRenderer = new br.com.cana.util.ImagemUtil.TabelaLinhaLimpaRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {

                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);

                if (c instanceof JLabel) {
                    ((JLabel) c).setHorizontalAlignment(SwingConstants.CENTER);
                }
                return c;
            }
        };

        for (int i = 0; i < tabela.getColumnCount(); i++) {
            tabela.getColumnModel().getColumn(i).setCellRenderer(centerRenderer);
        }

        tabela.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && tabela.getSelectedRow() != -1) {
                    executarAberturaPartida();
                }
            }
        });

        JScrollPane scroll = new JScrollPane(tabela);
        add(scroll, BorderLayout.CENTER); // O Centro expande automaticamente!

        // --- BOTÕES DE AÇÃO (Região SUL) ---
        JPanel painelBase = new JPanel(new FlowLayout(FlowLayout.CENTER));
        painelBase.setBackground(ImagemUtil.COR_FUNDO);

        ImagemUtil.BotaoGradienteCANA btnVerSumula = new ImagemUtil.BotaoGradienteCANA("VER SÚMULA DETALHADA");
        btnVerSumula.setPreferredSize(new Dimension(240, 50));
        btnVerSumula.addActionListener(e -> executarAberturaPartida());

        btnEditar = new ImagemUtil.BotaoGradienteCANA("EDITAR PARTIDA");
        btnEditar.setPreferredSize(new Dimension(220, 50));
        btnEditar.addActionListener(e -> executarEdicaoPartida());

        btnExcluir = new ImagemUtil.BotaoGradienteCANA("EXCLUIR PARTIDA");
        btnExcluir.setPreferredSize(new Dimension(220, 50));
        btnExcluir.addActionListener(e -> executarExclusaoPartida());

        painelBase.add(btnVerSumula);
        painelBase.add(btnEditar);
        painelBase.add(btnExcluir);
        add(painelBase, BorderLayout.SOUTH);

        // Carrega os dados do SQLite
        carregarPartidasDoBanco();
    }

    private void carregarPartidasDoBanco() {
        model.setRowCount(0);
        partidasCarregadas = null;

        Temporada temporada = (Temporada) cbPeriodo.getSelectedItem();
        // Temporada encerrada: só consulta. A API também recusa (409), aqui é para não oferecer.
        boolean encerrada = temporada != null && temporada.isEncerrada();
        lblSomenteLeitura.setText(temporada != null ? temporada.avisoSomenteLeitura() : " ");
        btnEditar.setEnabled(!encerrada);
        btnExcluir.setEnabled(!encerrada);

        if (temporada == null || temporada.getId() == null) {
            return; // Sem temporada (API fora do ar ou nenhuma cadastrada): tabela vazia
        }

        try {
            // Busca as partidas da temporada escolhida via API (id da temporada = ano)
            String json = ApiClient.get("/partidas?temporada=" + temporada.getId());

            java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<java.util.List<Partida>>() {
            }.getType();
            partidasCarregadas = ApiClient.GSON.fromJson(json, type);

            if (partidasCarregadas != null && !partidasCarregadas.isEmpty()) {
                for (Partida p : partidasCarregadas) {
                    // 🌟 CORREÇÃO MVC: A View continua usando os métodos da sua classe Partida
                    String dataFormatada = p.getDataPartidaFormatada();
                    String placarFormatado = p.getPlacarFormatado();

                    model.addRow(new Object[] { dataFormatada, p.getNomePartida(), placarFormatado });
                }
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar partidas da API: " + ex.getMessage(),
                    "Erro de Conexão", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void executarAberturaPartida() {
        int linhaSelecionada = tabela.getSelectedRow();

        if (linhaSelecionada == -1) {
            JOptionPane.showMessageDialog(this, "Selecione uma partida na lista primeiro!", "Aviso",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (partidasCarregadas == null || linhaSelecionada >= partidasCarregadas.size())
            return;
        Partida partidaIncompleta = partidasCarregadas.get(linhaSelecionada);
        System.out.println("👉 [DEBUG 1] ID da Partida Selecionada: " + partidaIncompleta.getId());

        try {
            // Busca os detalhes completos da partida via API pelo ID
            String json = ApiClient.get("/partidas/" + partidaIncompleta.getId());

            Partida partidaHistoricaCompleta = ApiClient.GSON.fromJson(json, Partida.class);

            if (partidaHistoricaCompleta != null) {
                if (partidaHistoricaCompleta.getJogadoresAzul() != null) {
                    System.out.println(
                            "👉 [DEBUG 3] Total Azul após API: " + partidaHistoricaCompleta.getJogadoresAzul().size());
                }
                if (partidaHistoricaCompleta.getJogadoresVermelho() != null) {
                    System.out.println("👉 [DEBUG 4] Total Vermelho após API: "
                            + partidaHistoricaCompleta.getJogadoresVermelho().size());
                }

                TelaPartidaLiveView telaLive = new TelaPartidaLiveView(partidaHistoricaCompleta, true);
                telaLive.setVisible(true);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar detalhes da partida: " + ex.getMessage(),
                    "Erro", JOptionPane.ERROR_MESSAGE);
        }
    }

    private Partida partidaSelecionada() {
        int linhaSelecionada = tabela.getSelectedRow();
        if (linhaSelecionada == -1 || partidasCarregadas == null || linhaSelecionada >= partidasCarregadas.size()) {
            JOptionPane.showMessageDialog(this, "Selecione uma partida na lista primeiro!", "Aviso",
                    JOptionPane.WARNING_MESSAGE);
            return null;
        }
        return partidasCarregadas.get(linhaSelecionada);
    }

    private void executarEdicaoPartida() {
        Partida selecionada = partidaSelecionada();
        if (selecionada == null)
            return;

        try {
            String json = ApiClient.get("/partidas/" + selecionada.getId());
            Partida completa = ApiClient.GSON.fromJson(json, Partida.class);
            if (completa == null)
                return;

            boolean semGrid = (completa.getGridAzul() == null || completa.getGridAzul().trim().isEmpty()
                    || completa.getGridAzul().trim().equals("[]"))
                    && (completa.getGridVermelho() == null || completa.getGridVermelho().trim().isEmpty()
                            || completa.getGridVermelho().trim().equals("[]"));
            if (semGrid) {
                JOptionPane.showMessageDialog(this,
                        "Esta partida não tem a escalação salva (registro antigo) e não pode ser editada.", "Aviso",
                        JOptionPane.WARNING_MESSAGE);
                return;
            }

            new TelaPartidaLiveView(completa, true, true, this::carregarPartidasDoBanco).setVisible(true);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar partida para edição: " + ex.getMessage(),
                    "Erro", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void executarExclusaoPartida() {
        Partida selecionada = partidaSelecionada();
        if (selecionada == null)
            return;

        int resp = JOptionPane.showConfirmDialog(this,
                "Excluir a partida '" + selecionada.getNomePartida() + "' (" + selecionada.getDataPartidaFormatada()
                        + ")?\nGols, cartões e presença dela saem das estatísticas. Essa ação não pode ser desfeita.",
                "Excluir Partida", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (resp != JOptionPane.YES_OPTION)
            return;

        try {
            ApiClient.delete("/partidas/" + selecionada.getId());
            JOptionPane.showMessageDialog(this, "Partida excluída.");
            carregarPartidasDoBanco();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao excluir partida: " + ex.getMessage(), "Erro",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}