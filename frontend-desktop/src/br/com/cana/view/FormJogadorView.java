package br.com.cana.view;

import br.com.cana.model.Endereco;
import br.com.cana.model.Jogador;
import br.com.cana.service.ApiClient;
import br.com.cana.util.*;

import javax.swing.*;
import javax.swing.text.MaskFormatter;
import java.awt.*;

public class FormJogadorView extends JFrame {

    private Jogador jogadorAtual = new Jogador();

    // Toolbar
    private JButton btnGravar, btnCancelar, btnAlterar, btnNovo, btnExcluir, btnReativar, btnPesquisa;

    /** Tamanho máximo do contato de emergência (a API recusa acima disso). */
    private static final int MAX_CONTATO_EMERGENCIA = 60;

    // Aba 1 - Dados pessoais
    private JTextField txtNome, txtApelido, txtLogradouro, txtNum, txtComplemento, txtBairro, txtCidade, txtUF;
    private JFormattedTextField txtDataNasc, txtCPF, txtRG, txtTelefone, txtTelEmergencia, txtCEP;
    private JTextField txtContatoEmergencia;

    // Aba 2 - Dados do grupo
    private JComboBox<String> cbPosicao;
    private JSpinner spNivel, spNumCamisa;
    // Novatos ainda não têm número de camisa definido; o spinner sozinho não
    // consegue representar "vazio", então este checkbox controla se
    // numCamisa é gravado como null.
    private JCheckBox chkSemNumeroCamisa;
    private JComboBox<Jogador> cbPadrinho;
    private JFormattedTextField txtDataAdmissao;

    public FormJogadorView() {
        setTitle("Gestor CANA - Cadastro de Jogador");
        ImagemUtil.configurarIcone(this);
        setSize(800, 600);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        configurarToolbar();

        UIManager.put("TabbedPane.focus", new Color(0, 0, 0, 0));
        UIManager.put("Button.focus", new Color(0, 0, 0, 0));
        UIManager.put("ComboBox.focus", new Color(0, 0, 0, 0));
        UIManager.put("CheckBox.focus", new Color(0, 0, 0, 0));
        UIManager.put("RadioButton.focus", new Color(0, 0, 0, 0));
        JTabbedPane abas = new JTabbedPane();
        abas.addTab("Dados pessoais", criarPainelPessoais());
        abas.addTab("Dados do grupo", criarPainelGrupo());

        add(abas, BorderLayout.CENTER);

        bloquearCampos(true);
    }

    private void configurarToolbar() {
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBackground(new Color(230, 230, 230));

        btnGravar = criarBotaoToolbar("Gravar");
        btnCancelar = criarBotaoToolbar("Cancelar");
        btnAlterar = criarBotaoToolbar("Alterar");
        btnNovo = criarBotaoToolbar("Novo");
        btnExcluir = criarBotaoToolbar("Excluir");
        btnReativar = criarBotaoToolbar("Reativar");
        btnReativar.setVisible(false); // só aparece no lugar do Excluir para inativos
        btnPesquisa = criarBotaoToolbar("Pesquisa");

        toolbar.add(btnGravar);
        toolbar.add(btnCancelar);
        toolbar.add(btnAlterar);
        toolbar.add(btnNovo);
        toolbar.add(btnExcluir);
        toolbar.add(btnReativar);
        toolbar.add(btnPesquisa);

        add(toolbar, BorderLayout.NORTH);

        // Ações
        btnNovo.addActionListener(e -> acaoNovo());
        btnGravar.addActionListener(e -> acaoSalvar());
        btnPesquisa.addActionListener(e -> acaoPesquisar());
        btnAlterar.addActionListener(e -> bloquearCampos(false));
        btnCancelar.addActionListener(e -> bloquearCampos(true));
        btnExcluir.addActionListener(e -> acaoExcluir());
        btnReativar.addActionListener(e -> acaoReativar());
    }

    private JPanel criarPainelPessoais() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(12, 10, 2, 10);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // RF07: grade de 4 colunas, em grupos (dados pessoais, contato e emergência, endereço),
        // sem buracos. As linhas pares de adicionarCampo são os rótulos; os títulos de
        // grupo usam a linha de rótulo de uma linha "vazia" (0, 3 e 5).
        txtDataAdmissao = criarCampoFormatado("##/##/####");

        // Dados pessoais: Nome, Apelido, Data de nascimento / CPF, RG
        adicionarTitulo(p, "Dados pessoais", gbc, 0);
        txtNome = new JTextField(30);
        txtApelido = new JTextField(15);
        txtDataNasc = criarCampoFormatado("##/##/####");
        txtCPF = criarCampoFormatado("###.###.###-##");
        txtRG = new JFormattedTextField();

        adicionarCampo(p, "Nome", txtNome, gbc, 1, 0, 2);
        adicionarCampo(p, "Apelido", txtApelido, gbc, 1, 2, 1);
        adicionarCampo(p, "Data de nasc.", txtDataNasc, gbc, 1, 3, 1);
        adicionarCampo(p, "CPF", txtCPF, gbc, 2, 0, 2);
        adicionarCampo(p, "RG", txtRG, gbc, 2, 2, 2);

        // Contato e emergência: telefone de emergência e contato de emergência lado a lado
        adicionarTitulo(p, "Contato e emergência", gbc, 3);
        txtTelefone = criarCampoFormatado("(##) #####-####");
        txtTelEmergencia = criarCampoFormatado("(##) #####-####");
        txtContatoEmergencia = new JTextField();
        limitarTamanho(txtContatoEmergencia, MAX_CONTATO_EMERGENCIA);
        txtContatoEmergencia.setToolTipText("Opcional. Ex.: Esposa, Mãe, Maria (esposa). Até "
                + MAX_CONTATO_EMERGENCIA + " caracteres.");

        adicionarCampo(p, "Telefone/cel", txtTelefone, gbc, 4, 0, 1);
        adicionarCampo(p, "Telefone emergência", txtTelEmergencia, gbc, 4, 1, 1);
        adicionarCampo(p, "Contato de emergência", txtContatoEmergencia, gbc, 4, 2, 2);

        // Endereço residencial: CEP, Logradouro, Num, Complemento / Bairro, Cidade, UF
        adicionarTitulo(p, "Endereço residencial", gbc, 5);
        txtCEP = criarCampoFormatado("#####-###");
        txtCEP.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent evt) {
                buscarCepNaInternet();
            }
        });
        txtLogradouro = new JTextField();
        txtNum = new JTextField(5);
        txtComplemento = new JTextField();

        adicionarCampo(p, "CEP", txtCEP, gbc, 6, 0, 1);
        adicionarCampo(p, "Logradouro", txtLogradouro, gbc, 6, 1, 1);
        adicionarCampo(p, "Num", txtNum, gbc, 6, 2, 1);
        adicionarCampo(p, "Complemento", txtComplemento, gbc, 6, 3, 1);

        txtBairro = new JTextField();
        txtCidade = new JTextField();
        txtUF = criarCampoFormatado("UU");

        adicionarCampo(p, "Bairro", txtBairro, gbc, 7, 0, 1);
        adicionarCampo(p, "Cidade", txtCidade, gbc, 7, 1, 2);
        adicionarCampo(p, "UF", txtUF, gbc, 7, 3, 1);

        return p;
    }

    /** Dados do grupo: Posição, Nível, Nº da camisa / Data de admissão, Padrinho. */
    private JPanel criarPainelGrupo() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(12, 10, 2, 10);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        cbPosicao = new JComboBox<>(new String[] { "Goleiro", "Zagueiro", "Lateral", "Volante", "Meia", "Atacante" });
        cbPosicao.setFocusable(false);

        cbPadrinho = new JComboBox<>();
        carregarPadrinhos();

        spNivel = new JSpinner(new SpinnerNumberModel(50, 1, 100, 1));
        spNumCamisa = new JSpinner(new SpinnerNumberModel(10, 1, 999, 1));

        chkSemNumeroCamisa = new JCheckBox("Sem número");
        chkSemNumeroCamisa.setToolTipText("Marque para novatos que ainda não têm número de camisa definido.");
        chkSemNumeroCamisa.addActionListener(e -> spNumCamisa.setEnabled(!chkSemNumeroCamisa.isSelected()));

        JPanel painelNumCamisa = new JPanel(new BorderLayout(6, 0));
        painelNumCamisa.setOpaque(false);
        painelNumCamisa.add(spNumCamisa, BorderLayout.CENTER);
        painelNumCamisa.add(chkSemNumeroCamisa, BorderLayout.EAST);

        adicionarCampo(p, "Posição", cbPosicao, gbc, 0, 0, 1);
        adicionarCampo(p, "Nível (1-100)", spNivel, gbc, 0, 1, 1);
        adicionarCampo(p, "Num da camisa", painelNumCamisa, gbc, 0, 2, 2);
        adicionarCampo(p, "Data de admissão *", txtDataAdmissao, gbc, 1, 0, 1);
        adicionarCampo(p, "Padrinho (Membro do CANA)", cbPadrinho, gbc, 1, 1, 3);

        // Empurra os campos para o topo da aba (sem isto a grade fica centralizada na vertical)
        GridBagConstraints resto = new GridBagConstraints();
        resto.gridx = 0;
        resto.gridy = 4;
        resto.weighty = 1.0;
        p.add(Box.createGlue(), resto);

        return p;
    }

    // --- Lógica de Ações ---

    private void acaoNovo() {
        jogadorAtual = new Jogador();
        jogadorAtual.setEndereco(new Endereco());
        limparCampos();
        carregarPadrinhos();
        chkSemNumeroCamisa.setSelected(false);
        spNumCamisa.setEnabled(true);
        bloquearCampos(false);
        txtNome.requestFocus();
    }

    private void acaoSalvar() {

        btnGravar.requestFocusInWindow();

        if (txtNome.getText().trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, "O nome do jogador é obrigatório.", "Erro de Validação",
                    JOptionPane.ERROR_MESSAGE);
            txtNome.requestFocus();
            return;
        }

        // Obrigatória: o lote de contribuições começa no mês de admissão (a API também recusa sem ela)
        if (br.com.cana.util.DateUtil.ler(txtDataAdmissao.getText()) == null) {
            JOptionPane.showMessageDialog(this, "A data de admissão é obrigatória (dd/mm/aaaa).",
                    "Erro de Validação", JOptionPane.ERROR_MESSAGE);
            txtDataAdmissao.requestFocus();
            return;
        }

        Object itemPadrinho = cbPadrinho.getSelectedItem();
        if (itemPadrinho instanceof Jogador) {
            Jogador padrinho = (Jogador) itemPadrinho;

            // 🔒 PROTEÇÃO: Só valida se o jogadorAtual já tiver um ID salvo (Edição)
            if (jogadorAtual.getId() != null && jogadorAtual.getId() > 0) {
                if (padrinho.getId() != null && padrinho.getId().equals(jogadorAtual.getId())) {
                    JOptionPane.showMessageDialog(this, "Um jogador não pode ser seu próprio padrinho!", "Erro",
                            JOptionPane.ERROR_MESSAGE);
                    return;
                }
            }
        }

        popularObjeto();
        

        // Se for um novo jogador (sem ID), zera o ID do endereço para evitar conflito na API
        if (jogadorAtual.getId() == null || jogadorAtual.getId() == 0) {
            if (jogadorAtual.getEndereco() != null) {
                jogadorAtual.getEndereco().setId(null);
            }
        }

        System.out.println("----- DEBUG DO SALVAR -----");
        System.out.println("O que o Java leu da tela: " + jogadorAtual.getNumCamisa());
        System.out.println("ID do Endereço indo pro banco: "
                + (jogadorAtual.getEndereco() != null ? jogadorAtual.getEndereco().getId() : "NULO (Correto)"));
        System.out.println("---------------------------");

        try {
            // 🌟 LER AS DATAS DENTRO DO TRY-CATCH
            System.out.println(">>> Lendo data de nascimento...");
            jogadorAtual.setDataNasc(br.com.cana.util.DateUtil.ler(txtDataNasc.getText()));

            System.out.println(">>> Lendo data de admissão...");
            jogadorAtual.setDataAdmissao(br.com.cana.util.DateUtil.ler(txtDataAdmissao.getText()));

            System.out.println(">>> Gerando JSON payload...");
            String payload = ApiClient.GSON.toJson(jogadorAtual);
            System.out.println(">>> Payload gerado: " + payload);

            String resultado;
            if (jogadorAtual.getId() != null && jogadorAtual.getId() > 0) {
                System.out.println(">>> Enviando PUT para a API...");
                resultado = ApiClient.putOuFalha("/jogadores/" + jogadorAtual.getId(), payload);
            } else {
                System.out.println(">>> Enviando POST para a API...");
                resultado = ApiClient.postOuFalha("/jogadores", payload);
            }

            System.out.println(">>> Resposta da API: " + resultado);

            // A API devolve o jogador salvo; sem um id nele, nada foi gravado.
            Jogador salvo = null;
            try {
                salvo = ApiClient.GSON.fromJson(resultado, Jogador.class);
            } catch (Exception ignorado) {
            }

            if (salvo != null && salvo.getId() != null && salvo.getId() > 0) {
                JOptionPane.showMessageDialog(this, "Jogador salvo com sucesso!");

                limparCampos();
                jogadorAtual = new Jogador();
                jogadorAtual.setEndereco(new br.com.cana.model.Endereco());

                bloquearCampos(true);
                carregarPadrinhos();
            } else {
                JOptionPane.showMessageDialog(this,
                        "O jogador NÃO foi salvo. Resposta inesperada da API:\n" + resultado, "Erro",
                        JOptionPane.ERROR_MESSAGE);
            }

        } catch (Exception ex) {
            ex.printStackTrace(); // 👈 Imprime o erro detalhado no terminal
            JOptionPane.showMessageDialog(this, "O jogador NÃO foi salvo.\n\n" + ex.getMessage(), "Erro",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void acaoPesquisar() {
        DialogBuscaView dialog = new DialogBuscaView(this);
        dialog.setVisible(true);

        Jogador escolhido = dialog.getJogadorSelecionado();
        if (escolhido != null) {
            this.jogadorAtual = escolhido;
            carregarPadrinhos();
            preencherCampos();
            // Inativo fica só para consulta até ser reativado
            bloquearCampos(!escolhido.getAtivo());
        }
    }

    private void acaoExcluir() {
        if (jogadorAtual.getId() == null || jogadorAtual.getId() == 0) {
            JOptionPane.showMessageDialog(this, "Selecione um jogador para excluir.");
            return;
        }

        int confirma = JOptionPane.showConfirmDialog(this, "Deseja realmente excluir " + jogadorAtual.getNome() + "?",
                "Confirmação", JOptionPane.YES_NO_OPTION);

        if (confirma == JOptionPane.YES_OPTION) {
            try {
                // Chamada DELETE para a API passando o ID do jogador
                ApiClient.delete("/jogadores/" + jogadorAtual.getId());

                limparCampos();
                bloquearCampos(true);
                JOptionPane.showMessageDialog(this, "Excluído com sucesso!");

            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao excluir jogador na API: " + ex.getMessage(), "Erro",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void acaoReativar() {
        Integer id = jogadorAtual.getId();
        if (id == null || id == 0) {
            return;
        }

        int confirma = JOptionPane.showConfirmDialog(this,
                "Reativar " + jogadorAtual.getNome() + "? Ele volta para o cadastro, contribuições e escalação.",
                "Confirmação", JOptionPane.YES_NO_OPTION);
        if (confirma != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            String resposta = ApiClient.put("/jogadores/" + id + "/reativar", "");
            if (resposta == null || !resposta.startsWith("Jogador reativado")) {
                JOptionPane.showMessageDialog(this, "Erro ao reativar jogador: " + resposta, "Erro",
                        JOptionPane.ERROR_MESSAGE);
                return;
            }

            // Recarrega do banco (a camisa pode ter sido liberada na reativação)
            jogadorAtual = ApiClient.GSON.fromJson(ApiClient.get("/jogadores/" + id), Jogador.class);
            carregarPadrinhos();
            preencherCampos();
            bloquearCampos(true);
            JOptionPane.showMessageDialog(this, resposta);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao reativar jogador na API: " + ex.getMessage(), "Erro",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void popularObjeto() {
        // 1. DADOS PESSOAIS BÁSICOS
        jogadorAtual.setNome(txtNome.getText().trim());
        jogadorAtual.setApelido(txtApelido.getText().trim());
        jogadorAtual.setDataNasc(DateUtil.ler(txtDataNasc.getText()));
        jogadorAtual.setCpf(TextoUtil.apenasNumeros(txtCPF.getText()));
        jogadorAtual.setRg(txtRG.getText().trim());
        jogadorAtual.setTelefone(txtTelefone.getText());
        jogadorAtual.setTelefoneEmergencia(txtTelEmergencia.getText());
        // Sempre manda a chave: "" quando vazio (a API grava null). Se fosse null, o Gson
        // omitiria a chave e a API manteria o contato antigo em vez de limpar.
        jogadorAtual.setContatoEmergencia(txtContatoEmergencia.getText().trim());

        // 2. ENDEREÇO (Acessando o objeto interno)
        Endereco end = jogadorAtual.getEndereco();
        if (end == null) {
            end = new Endereco();
            jogadorAtual.setEndereco(end);
        }
        end.setCep(txtCEP.getText());
        end.setLogradouro(txtLogradouro.getText().trim());
        end.setNumero(txtNum.getText().trim());
        end.setComplemento(txtComplemento.getText().trim());
        end.setBairro(txtBairro.getText().trim());
        end.setCidade(txtCidade.getText().trim());
        end.setEstado(txtUF.getText().trim());

        // 3. DADOS DO GRUPO
        jogadorAtual.setPosicao(cbPosicao.getSelectedItem().toString());

        // 4. VALIDAÇÃO DOS SPINNERS (O "Pulo do Gato" para não travar no número 11)
        try {
            spNivel.commitEdit();
            if (spNumCamisa.isEnabled()) {
                spNumCamisa.commitEdit();
            }
        } catch (java.text.ParseException e) {
            // Se o usuário digitar algo inválido, o Java ignora e mantém o último valor
            // válido
            System.err.println("Aviso: Erro na validação manual dos Spinners.");
        }

        // Agora sim, pega os valores (se o usuário digitou algo inválido, ele vai usar
        // o último valor válido, evitando travar a tela)
        jogadorAtual.setNivel(((Number) spNivel.getValue()).intValue());
        jogadorAtual.setNumCamisa(
                chkSemNumeroCamisa.isSelected() ? null : ((Number) spNumCamisa.getValue()).intValue());

        // 5. REGRA DO PADRINHO
        Jogador padrinhoSelecionado = (Jogador) cbPadrinho.getSelectedItem();
        if (padrinhoSelecionado != null && padrinhoSelecionado.getId() != null && padrinhoSelecionado.getId() > 0) {
            jogadorAtual.setPadrinhoId(padrinhoSelecionado.getId());
        } else {
            jogadorAtual.setPadrinhoId(null); // Usar null se não houver padrinho
        }
    }

    /**
     * Seleciona o item ignorando maiúsculas/minúsculas (o mobile grava "VOLANTE",
     * o desktop exibe "Volante"). Sem isso o combo ficava no primeiro item
     * ("Goleiro") e um novo salvamento sobrescrevia a posição real.
     */
    private void selecionarItem(JComboBox<String> combo, String valor) {
        if (valor == null || valor.trim().isEmpty()) return;
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (combo.getItemAt(i).equalsIgnoreCase(valor.trim())) {
                combo.setSelectedIndex(i);
                return;
            }
        }
        // Valor desconhecido: mantém o original em vez de trocar silenciosamente.
        combo.addItem(valor);
        combo.setSelectedItem(valor);
    }

    private void preencherCampos() {
        txtNome.setText(jogadorAtual.getNome());
        txtApelido.setText(jogadorAtual.getApelido());
        txtDataNasc.setText(br.com.cana.util.DateUtil.paraUsuario(jogadorAtual.getDataNasc()));
        txtDataAdmissao.setText(br.com.cana.util.DateUtil.paraUsuario(jogadorAtual.getDataAdmissao()));
        preencherMascarado(txtCPF, jogadorAtual.getCpf());
        txtRG.setText(jogadorAtual.getRg());
        preencherMascarado(txtTelefone, jogadorAtual.getTelefone());
        preencherMascarado(txtTelEmergencia, jogadorAtual.getTelefoneEmergencia());
        txtContatoEmergencia.setText(jogadorAtual.getContatoEmergencia());

        Endereco end = jogadorAtual.getEndereco();
        if (end != null) {
            preencherMascarado(txtCEP, end.getCep());
            txtLogradouro.setText(end.getLogradouro());
            txtNum.setText(end.getNumero());
            txtComplemento.setText(end.getComplemento());
            txtBairro.setText(end.getBairro());
            txtCidade.setText(end.getCidade());
            txtUF.setText(end.getEstado());
        }

        selecionarItem(cbPosicao, jogadorAtual.getPosicao());
        spNivel.setValue(jogadorAtual.getNivel());
        Integer numCamisaAtual = jogadorAtual.getNumCamisa();
        chkSemNumeroCamisa.setSelected(numCamisaAtual == null);
        spNumCamisa.setEnabled(numCamisaAtual != null);
        // SpinnerNumberModel não aceita null — mantém o spinner num valor
        // válido (mas desabilitado/ignorado) quando o jogador não tem número.
        spNumCamisa.setValue(numCamisaAtual != null ? numCamisaAtual : 10);

        if (jogadorAtual.getPadrinhoId() != null && jogadorAtual.getPadrinhoId() > 0) {
            for (int i = 0; i < cbPadrinho.getItemCount(); i++) {
                Jogador p = cbPadrinho.getItemAt(i);

                // Proteção contra ID nulo usando Objects.equals ou Integer.equals
                if (p != null && p.getId() != null && p.getId().equals(jogadorAtual.getPadrinhoId())) {
                    cbPadrinho.setSelectedIndex(i);
                    System.out.println("DEBUG: Padrinho selecionado na pesquisa: " + p.getNome());
                    break;
                }
            }
        } else {
            cbPadrinho.setSelectedIndex(0);
        }
    }

    // --- Métodos Auxiliares ---

    private void adicionarCampo(JPanel p, String label, JComponent comp, GridBagConstraints gbc, int y, int x,
            int width) {
        // --- 1. CONFIGURAÇÃO DO TÍTULO (LABEL) ---
        gbc.gridy = y * 2;
        gbc.gridx = x;
        gbc.gridwidth = width;
        gbc.weightx = 1.0; // Faz o campo esticar para ocupar a largura da tela

        // Insets: (topo, esquerda, baixo, direita)
        // Deixamos apenas 2 pixels de margem embaixo para "colar" no campo
        gbc.insets = new Insets(12, 10, 1, 10);

        p.add(new JLabel(label), gbc);

        // --- 2. CONFIGURAÇÃO DO CAMPO (TEXTFIELD / COMBO) ---
        gbc.gridy = (y * 2) + 1;

        // Zeramos a margem de cima (0) para não ter espaço vindo do campo
        gbc.insets = new Insets(0, 10, 12, 10);

        // Deixa o campo mais alto/robusto (preenche mais a tela verticalmente)
        gbc.ipady = 12;

        p.add(comp, gbc);

        // Reset importante para o próximo campo não herdar a altura extra
        gbc.ipady = 0;
    }

    /** Título de grupo (em negrito) ocupando a linha de rótulo "y" nas 4 colunas. */
    private void adicionarTitulo(JPanel p, String titulo, GridBagConstraints gbc, int y) {
        gbc.gridy = y * 2;
        gbc.gridx = 0;
        gbc.gridwidth = 4;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(y == 0 ? 0 : 10, 10, 0, 10);
        JLabel label = new JLabel(titulo);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        p.add(label, gbc);
    }

    /** Impede digitar ou colar além de "maximo" caracteres no campo. */
    private static void limitarTamanho(JTextField campo, int maximo) {
        ((javax.swing.text.AbstractDocument) campo.getDocument()).setDocumentFilter(
                new javax.swing.text.DocumentFilter() {
                    @Override
                    public void insertString(FilterBypass fb, int offset, String texto,
                            javax.swing.text.AttributeSet attr) throws javax.swing.text.BadLocationException {
                        replace(fb, offset, 0, texto, attr);
                    }

                    @Override
                    public void replace(FilterBypass fb, int offset, int tamanho, String texto,
                            javax.swing.text.AttributeSet attr) throws javax.swing.text.BadLocationException {
                        if (texto == null) {
                            texto = "";
                        }
                        int cabe = maximo - (fb.getDocument().getLength() - tamanho);
                        if (cabe <= 0) {
                            texto = "";
                        } else if (texto.length() > cabe) {
                            texto = texto.substring(0, cabe);
                        }
                        super.replace(fb, offset, tamanho, texto, attr);
                    }
                });
    }

    private JButton criarBotaoToolbar(String texto) {
        JButton btn = new JButton(texto);
        btn.setVerticalTextPosition(SwingConstants.BOTTOM);
        btn.setHorizontalTextPosition(SwingConstants.CENTER);
        btn.setFocusable(false);
        return btn;
    }

    /**
     * Preenche um campo com máscara a partir do valor salvo. O mobile grava só
     * os dígitos (ex.: CEP "13560000"), que não casam com a máscara "#####-###"
     * e o campo ficava em branco. Aqui os dígitos são encaixados na máscara.
     */
    private void preencherMascarado(JFormattedTextField campo, String valor) {
        String digitos = valor == null ? "" : valor.replaceAll("[^0-9]", "");
        if (digitos.isEmpty()) {
            campo.setValue(null);
            return;
        }
        if (campo.getFormatter() instanceof MaskFormatter mf) {
            String mascara = mf.getMask();
            if (mascara.chars().filter(c -> c == '#').count() == digitos.length()) {
                StringBuilder sb = new StringBuilder();
                int d = 0;
                for (char c : mascara.toCharArray()) {
                    sb.append(c == '#' ? digitos.charAt(d++) : c);
                }
                campo.setValue(sb.toString());
                return;
            }
        }
        campo.setValue(valor);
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

    private void bloquearCampos(boolean bloquear) {
        // Percorre todos os componentes dentro do JTabbedPane (ou do JFrame)
        configurarEstadoComponentes(getContentPane(), !bloquear);

        // A passagem genérica acima reabilita o spinner mesmo se "Sem número"
        // estiver marcado — reconcilia o estado real aqui.
        spNumCamisa.setEnabled(!bloquear && !chkSemNumeroCamisa.isSelected());

        // Regra específica para os botões da Toolbar
        btnGravar.setEnabled(!bloquear);
        btnCancelar.setEnabled(!bloquear);
        btnAlterar.setEnabled(bloquear); // Só altera se estiver bloqueado (modo visualização)
        btnNovo.setEnabled(bloquear);
        btnPesquisa.setEnabled(bloquear);
        btnExcluir.setEnabled(bloquear);

        // Jogador inativo: só consulta; Reativar ocupa o lugar do Excluir
        boolean inativo = jogadorAtual != null && !jogadorAtual.getAtivo();
        btnAlterar.setEnabled(bloquear && !inativo);
        btnExcluir.setVisible(!inativo);
        btnReativar.setVisible(inativo);
        btnReativar.setEnabled(bloquear);
    }

    // Método recursivo auxiliar para não repetir código
    private void configurarEstadoComponentes(Container container, boolean estado) {
        for (Component c : container.getComponents()) {
            if (c instanceof JTextField || c instanceof JComboBox || c instanceof JSpinner
                    || c instanceof JFormattedTextField || c instanceof JCheckBox) {
                c.setEnabled(estado);
            } else if (c instanceof Container) {
                // Se for um painel, chama o método para os filhos dele
                configurarEstadoComponentes((Container) c, estado);
            }
        }
    }

    private void limparCampos() {
        // Chama a função passando o container principal da tela
        limparRecursivo(getContentPane());

        // 2. 🌟 ZERA OS OBJETOS NA MEMÓRIA
        jogadorAtual = new Jogador();
        jogadorAtual.setEndereco(new br.com.cana.model.Endereco());
    }

    private void limparRecursivo(Container container) {
        for (Component c : container.getComponents()) {
            // Limpa campos de texto e campos formatados (CPF, RG, etc)
            if (c instanceof JTextField) {
                ((JTextField) c).setText("");
            }
            // Reseta as seleções dos ComboBox (Posição, Padrinho)
            else if (c instanceof JComboBox) {
                ((JComboBox<?>) c).setSelectedIndex(0);
            }
            // Reseta os Spinners (Nível, Num da camisa) para o valor mínimo
            else if (c instanceof JSpinner) {
                JSpinner spinner = (JSpinner) c;
                spinner.setValue(((SpinnerNumberModel) spinner.getModel()).getMinimum());
            }

            // Se encontrar outro painel ou aba dentro da tela, entra nele também
            else if (c instanceof Container) {
                limparRecursivo((Container) c);
            }
        }
    }

    private void carregarPadrinhos() {
        cbPadrinho.removeAllItems();

        // Adiciona uma opção "Nenhum" no topo
        Jogador nenhum = new Jogador();
        nenhum.setId(0);
        nenhum.setNome(" - Selecione um Padrinho (Opcional) - ");
        cbPadrinho.addItem(nenhum);

        // Busca todos os jogadores via API
        try {
            String json = ApiClient.get("/jogadores");

            java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<java.util.List<Jogador>>() {
            }.getType();

            java.util.List<Jogador> lista = ApiClient.GSON.fromJson(json, type);

            if (lista != null) {
                // 🎯 ORDENAÇÃO DE A a Z: Trata valores nulos no nome para não estourar exceção
                lista.sort((j1, j2) -> {
                    if (j1.getNome() == null)
                        return -1;
                    if (j2.getNome() == null)
                        return 1;
                    return j1.getNome().compareToIgnoreCase(j2.getNome());
                });

                for (Jogador j : lista) {
                    // Regra tratada contra null:
                    // Se jogadorAtual.getId() for null (cadastro novo), insere todos.
                    // Se for edição, só insere se o ID do padrinho for diferente do ID do jogador
                    // atual.
                    boolean eMesmoJogador = jogadorAtual.getId() != null
                            && j.getId() != null
                            && jogadorAtual.getId().equals(j.getId());

                    if (!eMesmoJogador) {
                        cbPadrinho.addItem(j);
                    }
                }
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao carregar lista de padrinhos da API: " + ex.getMessage(),
                    "Erro", JOptionPane.ERROR_MESSAGE);
        }

        cbPadrinho.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Jogador) {
                    setText(((Jogador) value).getNome());
                }
                return this;
            }
        });
    }

    private void buscarCepNaInternet() {
        // Pega o texto e limpa a máscara
        String cep = txtCEP.getText().replaceAll("[^0-9]", "");

        if (cep.length() == 8) {
            // Executa em uma Thread separada para a tela não dar uma "travadinha" enquanto
            // a internet carrega
            new Thread(() -> {
                java.util.Map<String, String> dados = br.com.cana.util.CepUtil.buscar(cep);

                if (!dados.isEmpty()) {
                    // O Swing exige que a atualização visual seja feita na Thread principal
                    SwingUtilities.invokeLater(() -> {
                        txtLogradouro.setText(dados.get("logradouro"));
                        txtBairro.setText(dados.get("bairro"));
                        txtCidade.setText(dados.get("cidade"));
                        txtUF.setText(dados.get("uf"));

                        // Joga o cursor automaticamente para o campo de "Número" para o usuário
                        // continuar digitando
                        txtNum.requestFocus();
                    });
                }
            }).start();
        }
    }
}