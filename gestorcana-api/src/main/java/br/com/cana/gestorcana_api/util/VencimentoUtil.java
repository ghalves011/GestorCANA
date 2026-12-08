package br.com.cana.gestorcana_api.util;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Vencimento da mensalidade (RN18): vence no dia 10. O mês atual só conta como vencido
 * a partir do dia 11. "hoje" deve ser a data de São Paulo (America/Sao_Paulo).
 */
public final class VencimentoUtil {

    public static final int DIA_VENCIMENTO = 10;

    private VencimentoUtil() {
    }

    /** Último mês já vencido do ano (0 = nenhum). Ex.: 08/12/2026 → 11; 11/12/2026 → 12. */
    public static int ultimoMesVencido(int ano, LocalDate hoje) {
        if (ano < hoje.getYear()) {
            return 12;
        }
        if (ano > hoje.getYear()) {
            return 0;
        }
        return hoje.getDayOfMonth() > DIA_VENCIMENTO ? hoje.getMonthValue() : hoje.getMonthValue() - 1;
    }

    /** Último mês vencido de todos (pode ser dezembro do ano anterior, nos dias 1 a 10 de janeiro). */
    public static YearMonth ultimoMesVencido(LocalDate hoje) {
        YearMonth atual = YearMonth.from(hoje);
        return hoje.getDayOfMonth() > DIA_VENCIMENTO ? atual : atual.minusMonths(1);
    }
}
