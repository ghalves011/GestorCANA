package br.com.cana.model;

/**
 * Prestação de contas de um mês já finalizado (GET /caixa/prestacao-contas, RF31).
 * O texto vem pronto da API, igual ao do mobile; aqui só se mostra, edita e envia.
 */
public class PrestacaoContas {

    private int ano;
    private int mes;
    private String referencia; // ex.: "Novembro/2026"
    private long adimplentes;
    private long inadimplentes;
    private long dm;
    private String texto;

    public PrestacaoContas() {
    }

    public int getAno() { return ano; }
    public int getMes() { return mes; }
    public String getReferencia() { return referencia; }
    public long getAdimplentes() { return adimplentes; }
    public long getInadimplentes() { return inadimplentes; }
    public long getDm() { return dm; }
    public String getTexto() { return texto; }
}
