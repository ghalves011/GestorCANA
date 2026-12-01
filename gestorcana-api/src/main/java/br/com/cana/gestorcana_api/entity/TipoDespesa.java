package br.com.cana.gestorcana_api.entity;

/**
 * Tipos de despesa (RN08). Lista fechada: não existe cadastro de novos tipos.
 * Se mudar algo aqui, mude também o CHECK ck_despesa_tipo (nova migração).
 */
public enum TipoDespesa {

    MATERIAL_ESPORTIVO("Material esportivo"),
    UNIFORMES("Uniformes"),
    MANUTENCAO_CAMPO("Manutenção do campo"),
    BEBIDAS_ALIMENTACAO("Bebidas e alimentação"),
    EVENTOS_PREMIACOES("Eventos e premiações"),
    TAXAS_SERVICOS("Taxas e serviços"),
    OUTROS("Outros");

    /** Texto mostrado nas telas. */
    private final String rotulo;

    TipoDespesa(String rotulo) {
        this.rotulo = rotulo;
    }

    public String getRotulo() {
        return rotulo;
    }
}
