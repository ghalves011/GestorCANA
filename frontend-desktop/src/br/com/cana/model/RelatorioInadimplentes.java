package br.com.cana.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Relatório de inadimplentes como a API devolve (GET /relatorios/inadimplentes):
 * quem deve, quais meses e quanto. Do maior para o menor total devido.
 */
public class RelatorioInadimplentes {

    private int ano;
    private int ateMes;
    private String referencia; // "Novembro/2026"
    private List<Inadimplente> inadimplentes = new ArrayList<>();
    private int quantidadeInadimplentes;
    private BigDecimal totalDevido;

    public RelatorioInadimplentes() {
    }

    public int getAno() { return ano; }
    public int getAteMes() { return ateMes; }
    public String getReferencia() { return referencia; }
    public List<Inadimplente> getInadimplentes() { return inadimplentes != null ? inadimplentes : new ArrayList<>(); }
    public int getQuantidadeInadimplentes() { return quantidadeInadimplentes; }
    public BigDecimal getTotalDevido() { return totalDevido != null ? totalDevido : BigDecimal.ZERO; }

    /** Uma linha: o jogador, os meses em aberto ("Out, Nov") e o total devido (já com o desconto). */
    public static class Inadimplente {
        private Integer jogadorId;
        private String apelido;
        private String nome;
        private String telefone; // "(19) 99999-9999"; nulo se o cadastro não tiver
        private String mesesAbreviados;
        private int quantidadeMeses;
        private BigDecimal totalDevido;

        public Inadimplente() {
        }

        public Integer getJogadorId() { return jogadorId; }
        public String getApelido() { return apelido; }
        public String getNome() { return nome; }
        public String getTelefone() { return telefone; }
        public String getMesesAbreviados() { return mesesAbreviados; }
        public int getQuantidadeMeses() { return quantidadeMeses; }
        public BigDecimal getTotalDevido() { return totalDevido != null ? totalDevido : BigDecimal.ZERO; }
    }
}
