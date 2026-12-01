package br.com.cana.view;

import javax.swing.*;
import br.com.cana.util.ImagemUtil;

/**
 * Projeto: Gestor de Partidas CANA
 * Menu Financeiro (mesmo padrão do Menu de Partida): Contribuições e Despesas.
 */
public class TelaMenuFinanceiroView extends JFrame {

    // Três posições de botão, centralizadas na altura do logo (125 a 475).
    // A terceira fica livre para o botão CAIXA (saldo), que entra num próximo cartão.
    private static final int X_BOTOES = 60;
    private static final int LARGURA_BOTAO = 300;
    private static final int ALTURA_BOTAO = 80;
    private static final int Y_POSICAO_1 = 110;
    private static final int Y_POSICAO_2 = 260;
    @SuppressWarnings("unused")
    private static final int Y_POSICAO_3 = 410; // reservado para CAIXA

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

        // CAIXA: próximo cartão, em (X_BOTOES, Y_POSICAO_3, LARGURA_BOTAO, ALTURA_BOTAO).

        // --- LOGO DO CANA ---
        ImagemUtil.LogoPainelCANA painelLogo = new ImagemUtil.LogoPainelCANA(350, 350);
        painelLogo.setBounds(400, 125, 350, 350);

        add(btnContribuicoes);
        add(btnDespesas);
        add(painelLogo);
    }
}
