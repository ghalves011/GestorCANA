package br.com.cana.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Despesa como a API devolve (RF13). Dinheiro sempre em BigDecimal (RNF11).
 * O total vem calculado pela API (RF16); o desktop não grava o total.
 */
public class Despesa {

    private Integer id;
    private String nome;
    private String descricao;
    private LocalDate data;
    private String tipo;       // valor do enum, ex.: "MATERIAL_ESPORTIVO"
    private String tipoRotulo; // ex.: "Material esportivo"
    private Integer quantidade;
    private BigDecimal valorUnitario;
    private BigDecimal total;

    public Despesa() {
    }

    // --- GETTERS E SETTERS ---

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }

    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }

    public LocalDate getData() { return data; }
    public void setData(LocalDate data) { this.data = data; }

    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }

    public String getTipoRotulo() { return tipoRotulo; }
    public void setTipoRotulo(String tipoRotulo) { this.tipoRotulo = tipoRotulo; }

    public Integer getQuantidade() { return quantidade; }
    public void setQuantidade(Integer quantidade) { this.quantidade = quantidade; }

    public BigDecimal getValorUnitario() { return valorUnitario; }
    public void setValorUnitario(BigDecimal valorUnitario) { this.valorUnitario = valorUnitario; }

    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
}
