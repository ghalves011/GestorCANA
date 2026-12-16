package br.com.cana.view;

import javax.swing.*;
import br.com.cana.util.ImagemUtil;

/**
 * Projeto: Gestor de Partidas CANA
 * Menu Financeiro (mesmo padrão do Menu de Partida): Contribuições, Despesas, Caixa
 * e Reajustar mensalidade.
 */
public class TelaMenuFinanceiroView extends JFrame {

    // Quatro posições de botão (70 px de altura e 30 px entre eles), centralizadas na altura
    // do logo (125 a 475): de 115 a 485, dentro dos 600 px da janela (cabe em 1366x768).
    private static final int X_BOTOES = 60;
    private static final int LARGURA_BOTAO = 300;
    private static final int ALTURA_BOTAO = 70;
    private static final int Y_POSICAO_1 = 115;
    private static final int Y_POSICAO_2 = 215;
    private static final int Y_POSICAO_3 = 315;
    private static final int Y_POSICAO_4 = 415;

    public TelaMenuFinanceiroView() {
        // --- CONFIGURAÇÕES DA JANELA ---
        setTitle("CANA - Menu Financeiro");
        ImagemUtil.configurarIcone(this);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(800, 600);
        setLocationRelativeTo(null);
        setLayout(null); // Posicionamento absoluto conforme o Figma (igual ao Menu de Partida)

        getContentPane().setBackground(ImagemUtil.COR_FUNDO);

        // --- BOTÕES (USANDO A CLASSE CENTRALIZADA) ---

        // Tela de contribuições que já existia (sem mudança nela)
        ImagemUtil.BotaoGradienteCANA btnContribuicoes = new ImagemUtil.BotaoGradienteCANA("CONTRIBUIÇÕES");
        btnContribuicoes.setBounds(X_BOTOES, Y_POSICAO_1, LARGURA_BOTAO, ALTURA_BOTAO);
        btnContribuicoes.addActionListener(e -> new ContribuicaoView().setVisible(true));

        ImagemUtil.BotaoGradienteCANA btnDespesas = new ImagemUtil.BotaoGradienteCANA("DESPESAS");
        btnDespesas.setBounds(X_BOTOES, Y_POSICAO_2, LARGURA_BOTAO, ALTURA_BOTAO);
        btnDespesas.addActionListener(e -> new FormDespesaView().setVisible(true));

        // Saldo, resumo do ano e prestação de contas (RF20, RF21, RF31)
        ImagemUtil.BotaoGradienteCANA btnCaixa = new ImagemUtil.BotaoGradienteCANA("CAIXA");
        btnCaixa.setBounds(X_BOTOES, Y_POSICAO_3, LARGURA_BOTAO, ALTURA_BOTAO);
        btnCaixa.addActionListener(e -> new TelaCaixaView().setVisible(true));

        // Vigências e reajuste do valor da mensalidade (exige a chave de acesso)
        ImagemUtil.BotaoGradienteCANA btnReajuste = new ImagemUtil.BotaoGradienteCANA("REAJUSTAR MENSALIDADE");
        btnReajuste.setBounds(X_BOTOES, Y_POSICAO_4, LARGURA_BOTAO, ALTURA_BOTAO);
        btnReajuste.addActionListener(e -> new TelaReajusteMensalidadeView().setVisible(true));

        // --- LOGO DO CANA ---
        ImagemUtil.LogoPainelCANA painelLogo = new ImagemUtil.LogoPainelCANA(350, 350);
        painelLogo.setBounds(400, 125, 350, 350);

        add(btnContribuicoes);
        add(btnDespesas);
        add(btnCaixa);
        add(btnReajuste);
        add(painelLogo);
    }
}
