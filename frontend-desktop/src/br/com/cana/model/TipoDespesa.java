package br.com.cana.model;

import java.util.Objects;

/**
 * Tipo de despesa vindo de GET /despesas/tipos (RN08).
 * A lista não é repetida no desktop: o combo é sempre montado a partir da API.
 */
public class TipoDespesa {

    public static final String OUTROS = "OUTROS";

    private String valor;  // ex.: "MATERIAL_ESPORTIVO" (o que é gravado)
    private String rotulo; // ex.: "Material esportivo" (o que aparece na tela)

    public TipoDespesa() {
    }

    public String getValor() {
        return valor;
    }

    public String getRotulo() {
        return rotulo;
    }

    public boolean isOutros() {
        return OUTROS.equals(valor);
    }

    // Texto exibido nos ComboBoxes
    @Override
    public String toString() {
        return rotulo != null ? rotulo : String.valueOf(valor);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TipoDespesa t && Objects.equals(valor, t.valor);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(valor);
    }
}
