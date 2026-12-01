package br.com.cana.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Dinheiro no formato brasileiro, sempre em BigDecimal (RNF11). Nunca usar double aqui.
 */
public class MoedaUtil {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    // "120", "120,5", "120,50", "1200,00", "1.200,00", "12.345.678,90"
    private static final Pattern FORMATO_BR = Pattern.compile("^(\\d{1,3}(\\.\\d{3})+|\\d+)(,\\d{1,2})?$");
    private static final Pattern MUITAS_CASAS = Pattern.compile("^[\\d.]+,\\d{3,}$");

    private MoedaUtil() {
    }

    /**
     * Converte o texto digitado ("120,00", "1.200,50", "R$ 3,5") para BigDecimal com 2 casas.
     * Devolve null se o texto estiver vazio.
     *
     * @throws IllegalArgumentException com uma mensagem para o usuário se o formato for inválido
     */
    public static BigDecimal ler(String texto) {
        if (texto == null) {
            return null;
        }
        String limpo = texto.replace("R$", "").replace(' ', ' ').replace(" ", "").trim();
        if (limpo.isEmpty()) {
            return null;
        }
        if (MUITAS_CASAS.matcher(limpo).matches()) {
            throw new IllegalArgumentException("O valor pode ter no máximo 2 casas decimais (ex.: 120,00).");
        }
        if (!FORMATO_BR.matcher(limpo).matches()) {
            throw new IllegalArgumentException("Valor inválido. Digite no formato 120,00 (vírgula para os centavos).");
        }
        String paraBigDecimal = limpo.replace(".", "").replace(',', '.');
        return new BigDecimal(paraBigDecimal).setScale(2, RoundingMode.UNNECESSARY);
    }

    /** "R$ 1.234,56" (com espaço comum, não o espaço especial do NumberFormat). */
    public static String formatar(BigDecimal valor) {
        return "R$ " + formatarSemSimbolo(valor);
    }

    /** "1.234,56": o formato usado no campo de digitação. */
    public static String formatarSemSimbolo(BigDecimal valor) {
        BigDecimal v = valor != null ? valor : BigDecimal.ZERO;
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(PT_BR));
        df.setRoundingMode(RoundingMode.HALF_EVEN);
        return df.format(v);
    }
}
