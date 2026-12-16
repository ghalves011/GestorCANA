package br.com.cana.gestorcana_api.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "contribuicao")
public class Contribuicao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "jogador_id")
    private Integer jogadorId;

    private Integer mes;
    private Integer ano;

    // Fonte da verdade (V4). Ver SituacaoContribuicao.
    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 10)
    private SituacaoContribuicao situacao;

    // Coluna legada: 1 para PAGO/DM, 0 para PENDENTE. Sempre derivada da situação
    // (ver sincronizarPago); fica só enquanto houver clientes antigos.
    private Integer pago;

    @Column(name = "datapagamento")
    private LocalDate dataPagamento;

    // RN19: consequência da situação (PAGO = valor devido, DM = 0, PENDENTE = mensalidade).
    private BigDecimal valor;

    // Valor cheio do mês, guardado à parte para o mês poder voltar a PENDENTE.
    @Column(name = "mensalidade", nullable = false, precision = 10, scale = 2)
    private BigDecimal mensalidade;

    // RN21: 0 <= desconto <= mensalidade. Fica guardado mesmo depois de PAGO ou D.M.
    @Column(name = "desconto", nullable = false, precision = 10, scale = 2)
    private BigDecimal desconto = BigDecimal.ZERO;

    /**
     * Mantém a coluna "pago" igual à situação antes de gravar.
     * Registro criado só com "pago" (código legado/testes) ganha a situação equivalente.
     * Sem mensalidade, usa o "valor" informado; sem nenhum dos dois, a gravação falha
     * (mensalidade é NOT NULL): não existe valor padrão. Os lotes usam a vigência (V7).
     */
    @PrePersist
    @PreUpdate
    void sincronizarPago() {
        if (situacao == null) {
            situacao = (pago != null && pago == 1) ? SituacaoContribuicao.PAGO : SituacaoContribuicao.PENDENTE;
        }
        pago = situacao.comoPagoLegado();
        if (desconto == null) {
            desconto = BigDecimal.ZERO;
        }
        if (mensalidade == null && valor != null && valor.signum() > 0) {
            mensalidade = valor;
        }
    }

    /** Mensalidade - desconto (nunca negativo). Sem mensalidade (objeto ainda não gravado), zero. */
    public BigDecimal getValorDevido() {
        BigDecimal base = mensalidade != null ? mensalidade : BigDecimal.ZERO;
        BigDecimal d = desconto != null ? desconto : BigDecimal.ZERO;
        return base.subtract(d).max(BigDecimal.ZERO);
    }

    /**
     * RN20/RN21: só é dívida o mês PENDENTE com valor devido maior que zero.
     * D.M, pago e desconto de 100% não são dívida.
     */
    public boolean isDivida() {
        return getSituacaoEfetiva() == SituacaoContribuicao.PENDENTE && getValorDevido().signum() > 0;
    }

    /** Desconto de 100%: diferente do D.M, aparece como "Desc. 100%". */
    public boolean isDescontoIntegral() {
        return desconto != null && desconto.signum() > 0 && getValorDevido().signum() == 0;
    }

    /** Situação mesmo de um objeto ainda não gravado (deduzida do "pago"). */
    public SituacaoContribuicao getSituacaoEfetiva() {
        if (situacao != null) {
            return situacao;
        }
        return (pago != null && pago == 1) ? SituacaoContribuicao.PAGO : SituacaoContribuicao.PENDENTE;
    }

    // Getters e Setters
    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Integer getJogadorId() { return jogadorId; }
    public void setJogadorId(Integer jogadorId) { this.jogadorId = jogadorId; }
    public Integer getMes() { return mes; }
    public void setMes(Integer mes) { this.mes = mes; }
    public Integer getAno() { return ano; }
    public void setAno(Integer ano) { this.ano = ano; }

    public SituacaoContribuicao getSituacao() { return situacao; }
    /** Também atualiza a coluna legada "pago". */
    public void setSituacao(SituacaoContribuicao situacao) {
        this.situacao = situacao;
        if (situacao != null) {
            this.pago = situacao.comoPagoLegado();
        }
    }

    public Integer getPago() { return pago; }
    /**
     * Legado: prefira setSituacao. Só vale para registros sem situação definida;
     * nos demais, a situação prevalece ao gravar.
     */
    public void setPago(Integer pago) { this.pago = pago; }

    public LocalDate getDataPagamento() { return dataPagamento; }
    public void setDataPagamento(LocalDate dataPagamento) { this.dataPagamento = dataPagamento; }
    public BigDecimal getValor() { return valor; }
    public void setValor(BigDecimal valor) { this.valor = valor; }
    public BigDecimal getMensalidade() { return mensalidade; }
    public void setMensalidade(BigDecimal mensalidade) { this.mensalidade = mensalidade; }
    public BigDecimal getDesconto() { return desconto; }
    public void setDesconto(BigDecimal desconto) { this.desconto = desconto; }
}
