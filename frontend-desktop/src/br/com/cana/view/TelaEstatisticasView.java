package br.com.cana.view;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

import java.awt.*;

import br.com.cana.model.Temporada;
import br.com.cana.service.ApiClient;
import br.com.cana.service.TemporadaService;
import br.com.cana.util.ImagemUtil;

/**
 * Projeto: Gestor de Partidas CANA
 * Tela de Estatísticas Gerais - ADS 2026
 * * @author Guilherme Alves
 */
public class TelaEstatisticasView extends JFrame {

    private JTable tabela;
    private DefaultTableModel model;
    private JComboBox<Temporada> cbPeriodo;
    private JLabel lblSomenteLeitura;

    public TelaEstatisticasView() {

        setTitle("CANA - Estatísticas de Jogadores");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(800, 600);
        setLocationRelativeTo(null);
        getContentPane().setBackground(ImagemUtil.COR_FUNDO);
        ImagemUtil.configurarIcone(this);

        // Layout dinâmico principal com margens
        setLayout(new BorderLayout(15, 15));
        ((JComponent) getContentPane()).setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        // --- TÍTULO E FILTRO (Região NORTE) ---
        JPanel painelTopo = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        painelTopo.setBackground(ImagemUtil.COR_FUNDO);

        JLabel lblFiltro = new JLabel("Selecione o período / Temporada:");
        lblFiltro.setFont(new Font("SansSerif", Font.BOLD, 14));
        painelTopo.add(lblFiltro);

        // Temporadas vindas da API, com a vigente pré-selecionada.
        // O combo guarda o objeto Temporada, então não há texto para converter em número.
        cbPeriodo = new JComboBox<>();
        cbPeriodo.setPreferredSize(new Dimension(250, 30));
        try {
            TemporadaService.preencherCombo(cbPeriodo);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar as temporadas da API: " + ex.getMessage(),
                    "Erro de Conexão", JOptionPane.ERROR_MESSAGE);
        }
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

        // --- EVENTO DO JCOMBOBOX ---
        // Registrado depois de preencher, para não disparar antes da tabela existir.
        cbPeriodo.addActionListener(e -> carregarTemporadaSelecionada());

        // --- TABELA DE ESTATÍSTICAS (Região CENTRO) ---
        // Utilizando os ícones universais para dar a cara do rascunho
        String[] colunas = { "Apelido", "⚽ Gols", "C.A.", "C.V.", "Presença %" };
        model = new DefaultTableModel(colunas, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false; // Tabela 100% bloqueada para edição
            }
        };

        tabela = new JTable(model);
        tabela.setRowHeight(30);
        tabela.setFont(new Font("SansSerif", Font.PLAIN, 14));
        tabela.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 14));
        tabela.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        // 🌟 AJUSTE VISUAL: Linhas horizontais e VERITCAIS ativadas
        tabela.setShowHorizontalLines(true);
        tabela.setShowVerticalLines(true); // Exibe divisórias das colunas
        tabela.setGridColor(new Color(0xE0E0E0));
        tabela.setIntercellSpacing(new Dimension(1, 1));

        // --- ÍCONES CUSTOMIZADOS PARA OS CARTÕES ---
        // Desenhamos os cartões na mão para garantir que fiquem 100% preenchidos em
        // qualquer PC
        Icon iconeCartaoAmarelo = new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                g.setColor(new Color(255, 204, 0)); // Amarelo vivo (cor de cartão mesmo)
                g.fillRect(x, y, 12, 16); // Desenha o retângulo preenchido (largura 12, altura 16)
                g.setColor(Color.DARK_GRAY);
                g.drawRect(x, y, 12, 16); // Bordinha escura para destacar do fundo
            }

            @Override
            public int getIconWidth() {
                return 12;
            }

            @Override
            public int getIconHeight() {
                return 16;
            }
        };

        Icon iconeCartaoVermelho = new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                g.setColor(Color.RED); // Vermelho puro
                g.fillRect(x, y, 12, 16);
                g.setColor(Color.DARK_GRAY);
                g.drawRect(x, y, 12, 16);
            }

            @Override
            public int getIconWidth() {
                return 12;
            }

            @Override
            public int getIconHeight() {
                return 16;
            }
        };

        // --- RENDERER CUSTOMIZADO PARA O CABEÇALHO ---
        DefaultTableCellRenderer customHeaderRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {

                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                JLabel label = (JLabel) c;

                // Limpa qualquer ícone que já exista (para não duplicar nas outras colunas)
                label.setIcon(null);

                // 1. Alinhamento Dinâmico
                if (column == 0) {
                    label.setHorizontalAlignment(SwingConstants.LEFT);
                    ((JComponent) c).setBorder(BorderFactory.createCompoundBorder(
                            UIManager.getBorder("TableHeader.cellBorder"),
                            BorderFactory.createEmptyBorder(0, 10, 0, 0)));
                } else {
                    label.setHorizontalAlignment(SwingConstants.CENTER);
                    ((JComponent) c).setBorder(UIManager.getBorder("TableHeader.cellBorder"));
                }

                // 2. Garante que a fonte continue em negrito e preta
                c.setFont(new Font("SansSerif", Font.BOLD, 14));
                c.setForeground(Color.BLACK);

                // 3. Aplica os ícones desenhados nas colunas corretas
                if (column == 2) { // Coluna Amarelos
                    label.setIcon(iconeCartaoAmarelo);
                } else if (column == 3) { // Coluna Vermelhos
                    label.setIcon(iconeCartaoVermelho);
                }

                return c;
            }
        };

        // Aplica esse visualizador em todas as colunas do cabeçalho
        for (int i = 0; i < tabela.getColumnCount(); i++) {
            tabela.getColumnModel().getColumn(i).setHeaderRenderer(customHeaderRenderer);
        }

        // --- ORDENAÇÃO DAS COLUNAS (TableRowSorter) ---
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
        tabela.setRowSorter(sorter);

        // Comparador customizado para as colunas de Gols e Cartões (String para
        // Integer)
        java.util.Comparator<Object> comparadorNumerico = (o1, o2) -> {
            int v1 = o1 != null ? (int) Math.round(Double.parseDouble(o1.toString().trim())) : 0;
            int v2 = o2 != null ? (int) Math.round(Double.parseDouble(o2.toString().trim())) : 0;
            return Integer.compare(v1, v2);
        };

        java.util.Comparator<Object> comparadorPorcentagem = (o1, o2) -> {
            int v1 = o1 != null ? (int) Math.round(Double.parseDouble(o1.toString().replace("%", "").trim())) : 0;
            int v2 = o2 != null ? (int) Math.round(Double.parseDouble(o2.toString().replace("%", "").trim())) : 0;
            return Integer.compare(v1, v2);
        };

        // Aplicando os comparadores nas colunas corretas
        sorter.setComparator(1, comparadorNumerico); // ⚽ Gols
        sorter.setComparator(2, comparadorNumerico); // 🟨 C.A.
        sorter.setComparator(3, comparadorNumerico); // 🟥 C.V.
        sorter.setComparator(4, comparadorPorcentagem); // Presença %

        // --- CONFIGURAÇÃO DE ALINHAMENTO DAS CÉLULAS ---

        // 1. Renderer para alinhar à Esquerda (Usado no Apelido)
        DefaultTableCellRenderer leftRenderer = new DefaultTableCellRenderer();
        leftRenderer.setHorizontalAlignment(SwingConstants.LEFT);
        // Adiciona um pequeno padding (margem) à esquerda para não colar na linha
        leftRenderer.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));

        // 2. Renderer para Centralizar (Usado nos Gols, Cartões e Presença)
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(SwingConstants.CENTER);

        // Aplicando as regras de alinhamento nas colunas
        tabela.getColumnModel().getColumn(0).setCellRenderer(leftRenderer); // Apelido
        for (int i = 1; i < tabela.getColumnCount(); i++) {
            tabela.getColumnModel().getColumn(i).setCellRenderer(centerRenderer); // Demais colunas
        }

        // Ajuste de largura das colunas (Opcional, para deixar a coluna de Nome maior)
        tabela.getColumnModel().getColumn(0).setPreferredWidth(250);
        tabela.getColumnModel().getColumn(1).setPreferredWidth(80);
        tabela.getColumnModel().getColumn(2).setPreferredWidth(80);
        tabela.getColumnModel().getColumn(3).setPreferredWidth(80);
        tabela.getColumnModel().getColumn(4).setPreferredWidth(100);

        JScrollPane scroll = new JScrollPane(tabela);
        add(scroll, BorderLayout.CENTER); // Preenche todo o resto da tela

        carregarTemporadaSelecionada();
    }

    private void carregarTemporadaSelecionada() {
        Temporada temporada = (Temporada) cbPeriodo.getSelectedItem();
        lblSomenteLeitura.setText(temporada != null ? temporada.avisoSomenteLeitura() : " ");
        if (temporada == null || temporada.getId() == null) {
            model.setRowCount(0); // Sem temporada: tabela vazia
            return;
        }
        carregarEstatisticas(temporada.getId());
    }

    private void carregarEstatisticas(int temporadaId) {
        model.setRowCount(0); // Limpa a tabela

        try {
            // Busca as estatísticas da temporada via API
            String json = ApiClient.get("/estatisticas?temporada=" + temporadaId);

            com.google.gson.Gson gson = ApiClient.GSON;
            java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<java.util.List<Object[]>>() {
            }.getType();

            java.util.List<Object[]> dados = gson.fromJson(json, type);

            if (dados != null) {
                for (Object[] linha : dados) {
                    if (linha != null) {
                        model.addRow(linha);
                    }
                }
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar estatísticas da API: " + ex.getMessage(),
                    "Erro de Conexão", JOptionPane.ERROR_MESSAGE);
        }
    }
}