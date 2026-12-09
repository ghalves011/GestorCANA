package br.com.cana.gestorcana_api.util;

import java.time.LocalDate;

/**
 * A regra de "mês cobrável" num lugar só: um mês só pode ser cobrado, contado ou considerado
 * dívida a partir do mês da admissão do jogador, ou seja, (ano, mes) >= (ano, mês) da admissão.
 * O dia não importa: quem entrou em 25/08 já deve agosto.
 *
 * Os lotes antigos foram gerados de janeiro a dezembro para todos, antes desta regra. Por isso
 * existem linhas PENDENTE de meses anteriores à admissão: elas continuam no banco, só não contam.
 *
 * Sem data de admissão (cadastros antigos), todos os meses são cobráveis.
 *
 * É só a parte da admissão. Para ser dívida vencida o mês ainda precisa estar PENDENTE com valor
 * devido maior que zero (Contribuicao.isDivida), já ter vencido (VencimentoUtil) e ser de um
 * jogador ativo e não isento (RegraJogador).
 *
 * Use primeiroMes/cobravel no código e CONDICAO_SQL nas consultas: não repita a condição.
 */
public final class MesCobravel {

    /**
     * A mesma regra para as consultas, JPQL ou SQL nativo. Exige os apelidos "c" (contribuicao)
     * e "j" (jogador). Em SQL nativo, dataAdmissao vira a coluna dataadmissao (o PostgreSQL
     * não diferencia maiúsculas em nomes sem aspas).
     */
    public static final String CONDICAO_SQL = "(j.dataAdmissao IS NULL OR (c.ano * 12 + c.mes) >= "
            + "(EXTRACT(YEAR FROM j.dataAdmissao) * 12 + EXTRACT(MONTH FROM j.dataAdmissao)))";

    private MesCobravel() {
    }

    /**
     * Primeiro mês cobrável do ano: admissão em ano anterior (ou sem data) = 1; no próprio ano =
     * o mês da admissão; em ano futuro = 13, ou seja, nenhum mês do ano.
     */
    public static int primeiroMes(int ano, LocalDate admissao) {
        if (admissao == null || admissao.getYear() < ano) {
            return 1;
        }
        return admissao.getYear() > ano ? 13 : admissao.getMonthValue();
    }

    public static boolean cobravel(int ano, int mes, LocalDate admissao) {
        return mes >= primeiroMes(ano, admissao);
    }
}
