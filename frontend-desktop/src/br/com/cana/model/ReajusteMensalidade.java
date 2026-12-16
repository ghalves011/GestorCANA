package br.com.cana.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Valor da mensalidade com vigência e reajuste, como a API devolve (/mensalidade).
 * Dinheiro sempre em BigDecimal (RNF11).
 */
public final class ReajusteMensalidade {

    private ReajusteMensalidade() {
    }

    /** GET /mensalidade/vigente: o valor e desde quando ele vale. */
    public static class Vigente {
        private BigDecimal valor;
        private int anoInicio;
        private int mesInicio;

        public BigDecimal getValor() { return valor; }
        public int getAnoInicio() { return anoInicio; }
        public int getMesInicio() { return mesInicio; }
    }

    /** Uma linha de GET /mensalidade/valores. referencia: "Julho/2026". criadoEm vem como texto ISO. */
    public static class Vigencia {
        private Integer id;
        private int ano;
        private int mesInicio;
        private String referencia;
        private BigDecimal valor;
        private String criadoEm;

        public Integer getId() { return id; }
        public int getAno() { return ano; }
        public int getMesInicio() { return mesInicio; }
        public String getReferencia() { return referencia; }
        public BigDecimal getValor() { return valor; }
        public String getCriadoEm() { return criadoEm; }
    }

    /** Prévia (e resultado) do reajuste. O "resumo" já vem pronto da API. */
    public static class Previa {
        private int ano;
        private int mesInicio;
        private int mesFim;
        private BigDecimal valorNovo;
        private boolean vigenciaExistente;
        private int mesesAlterados;
        private int jogadores;
        private List<QuitadoPorDesconto> quitadosPorDesconto = new ArrayList<>();
        private long pendentesAnosSeguintes;
        private String resumo;

        public int getAno() { return ano; }
        public int getMesInicio() { return mesInicio; }
        public int getMesFim() { return mesFim; }
        public BigDecimal getValorNovo() { return valorNovo; }
        public boolean isVigenciaExistente() { return vigenciaExistente; }
        public int getMesesAlterados() { return mesesAlterados; }
        public int getJogadores() { return jogadores; }
        public List<QuitadoPorDesconto> getQuitadosPorDesconto() {
            return quitadosPorDesconto != null ? quitadosPorDesconto : new ArrayList<>();
        }
        public long getPendentesAnosSeguintes() { return pendentesAnosSeguintes; }
        public String getResumo() { return resumo; }
    }

    /** Mês cujo desconto fica igual ou maior que o novo valor: quita como PAGO com R$ 0,00 (RN21). */
    public static class QuitadoPorDesconto {
        private int jogadorId;
        private String jogador;
        private int mes;
        private String referencia;
        private BigDecimal mensalidadeAtual;
        private BigDecimal desconto;
        private BigDecimal descontoNovo;

        public int getJogadorId() { return jogadorId; }
        public String getJogador() { return jogador; }
        public int getMes() { return mes; }
        public String getReferencia() { return referencia; }
        public BigDecimal getMensalidadeAtual() { return mensalidadeAtual; }
        public BigDecimal getDesconto() { return desconto; }
        public BigDecimal getDescontoNovo() { return descontoNovo; }
    }

    /** Corpo do 409 do POST /mensalidade/reajuste sem a confirmação dos descontos. */
    public static class ConflitoDescontos {
        private String mensagem;
        private List<QuitadoPorDesconto> quitadosPorDesconto = new ArrayList<>();

        public String getMensagem() { return mensagem; }
        public List<QuitadoPorDesconto> getQuitadosPorDesconto() {
            return quitadosPorDesconto != null ? quitadosPorDesconto : new ArrayList<>();
        }
    }
}
