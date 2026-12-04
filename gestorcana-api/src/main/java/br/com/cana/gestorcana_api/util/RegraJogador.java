package br.com.cana.gestorcana_api.util;

import br.com.cana.gestorcana_api.entity.Jogador;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Regras de cadastro do jogador num lugar só.
 * Toda consulta, tela e contagem usa estes métodos: não repita as condições.
 *
 * - Goleiro: posição contém "GOLEIRO". É isento de mensalidade: não recebe lote e
 *   não aparece em Contribuições, mas aparece normalmente nas Estatísticas.
 * - Avulso (RN23): nome contém "avulso" (sem diferenciar maiúsculas e acentos).
 *   Cadastro genérico para visitantes: isento, sem lote, fora de Contribuições e
 *   oculto na tabela de Estatísticas. Os gols, cartões e presenças dele continuam
 *   gravados e contando em todos os cálculos.
 *
 * As contribuições já gravadas de goleiros e avulsos continuam no banco: só deixam
 * de aparecer e de contar.
 */
public final class RegraJogador {

    private RegraJogador() {
    }

    public static boolean ehGoleiro(Jogador j) {
        return j != null && j.getPosicao() != null
                && j.getPosicao().trim().toUpperCase(Locale.ROOT).contains("GOLEIRO");
    }

    /** RN23: olha só o NOME (não o apelido). */
    public static boolean ehAvulso(Jogador j) {
        return j != null && semAcentoMinusculo(j.getNome()).contains("avulso");
    }

    /** Goleiro ou avulso: nunca é inadimplente (podeJogar, pendências, contagens). */
    public static boolean isentoMensalidade(Jogador j) {
        return ehGoleiro(j) || ehAvulso(j);
    }

    /**
     * Recebe lote de contribuições e aparece nas matrizes de Contribuições (e na busca delas).
     * Nenhum isento de mensalidade (goleiro ou avulso) participa.
     */
    public static boolean participaDasContribuicoes(Jogador j) {
        return !isentoMensalidade(j);
    }

    /** Aparece como linha na tabela de Estatísticas (só a exibição; os números não mudam). */
    public static boolean apareceNasEstatisticas(Jogador j) {
        return !ehAvulso(j);
    }

    /**
     * Ids dos isentos de mensalidade, para as consultas JPQL/SQL usarem a mesma regra
     * (c.jogadorId NOT IN :idsIsentos) sem duplicar a condição no banco.
     */
    public static List<Integer> idsIsentosMensalidade(Collection<Jogador> jogadores) {
        List<Integer> ids = new ArrayList<>();
        if (jogadores != null) {
            for (Jogador j : jogadores) {
                if (j.getId() != null && isentoMensalidade(j)) {
                    ids.add(j.getId());
                }
            }
        }
        return ids;
    }

    static String semAcentoMinusculo(String texto) {
        if (texto == null) {
            return "";
        }
        String decomposto = Normalizer.normalize(texto, Normalizer.Form.NFD);
        return decomposto.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
