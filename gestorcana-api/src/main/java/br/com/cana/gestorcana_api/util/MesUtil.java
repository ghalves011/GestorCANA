package br.com.cana.gestorcana_api.util;

import java.util.List;

/**
 * Nomes dos meses em português, sem depender do Locale da JVM
 * (o DateTimeFormatter abrevia "out." com ponto e minúsculo).
 */
public final class MesUtil {

    private static final List<String> NOMES = List.of("Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
            "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro");

    private static final List<String> ABREVIADOS = List.of("Jan", "Fev", "Mar", "Abr", "Mai", "Jun",
            "Jul", "Ago", "Set", "Out", "Nov", "Dez");

    private MesUtil() {
    }

    /** "Novembro" (mes de 1 a 12). */
    public static String nome(int mes) {
        return NOMES.get(mes - 1);
    }

    /** "Nov" (mes de 1 a 12). */
    public static String abreviado(int mes) {
        return ABREVIADOS.get(mes - 1);
    }

    /** "Novembro/2026". */
    public static String referencia(int mes, int ano) {
        return nome(mes) + "/" + ano;
    }
}
