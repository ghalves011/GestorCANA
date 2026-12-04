package br.com.cana.gestorcana_api.dto;

import java.util.List;

/**
 * Uma linha da matriz detalhada de contribuições (GET /contribuicoes/detalhada).
 *
 * nome        : nome de exibição padrão (apelido; o nome quando não há apelido).
 * apelido     : apelido cadastrado (pode vir null).
 * nomeCompleto: nome do cadastro.
 * meses       : sempre 12 posições (índice 0 = janeiro); mês sem registro (lote não gerado) vem null.
 */
public record LinhaContribuicaoDTO(
        Integer jogadorId,
        String nome,
        String apelido,
        String nomeCompleto,
        List<MesContribuicaoDTO> meses
) {
}
