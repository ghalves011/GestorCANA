package br.com.cana.gestorcana_api.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Vigência da mensalidade (V7): a partir de mesInicio/ano, a mensalidade é "valor".
 * O valor de um mês é o da vigência mais recente até ele (MensalidadeService.valorVigente).
 */
@Entity
@Table(name = "valor_mensalidade")
public class ValorMensalidade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private Integer ano;

    @Column(name = "mes_inicio", nullable = false)
    private Integer mesInicio;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal valor;

    @CreationTimestamp
    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Integer getAno() { return ano; }
    public void setAno(Integer ano) { this.ano = ano; }
    public Integer getMesInicio() { return mesInicio; }
    public void setMesInicio(Integer mesInicio) { this.mesInicio = mesInicio; }
    public BigDecimal getValor() { return valor; }
    public void setValor(BigDecimal valor) { this.valor = valor; }
    public LocalDateTime getCriadoEm() { return criadoEm; }
    public void setCriadoEm(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }
}
