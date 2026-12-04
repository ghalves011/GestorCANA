package br.com.cana.gestorcana_api.entity;

/**
 * Situação de uma contribuição mensal (RF28, RN19).
 * Os valores são os mesmos do CHECK ck_contribuicao_situacao (V4).
 */
public enum SituacaoContribuicao {

    /** Ainda não pago. Não entra no saldo. É dívida se o valor devido for maior que zero. */
    PENDENTE,

    /** Pago: o valor gravado é o valor devido (mensalidade - desconto). */
    PAGO,

    /** Dispensa de Mensalidade (RN20): vale R$ 0,00 e não é dívida. */
    DM;

    /** Valor da coluna legada "pago" (PAGO e DM = 1, PENDENTE = 0). */
    public int comoPagoLegado() {
        return this == PENDENTE ? 0 : 1;
    }
}
