package br.com.cana.gestorcana_api.dto;

import br.com.cana.gestorcana_api.entity.ValorMensalidade;
import br.com.cana.gestorcana_api.util.MesUtil;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Uma vigência da mensalidade (GET /mensalidade/valores). referencia: "Julho/2026". */
public record ValorMensalidadeDTO(
        Integer id,
        int ano,
        int mesInicio,
        String referencia,
        BigDecimal valor,
        LocalDateTime criadoEm
) {
    public static ValorMensalidadeDTO de(ValorMensalidade v) {
        return new ValorMensalidadeDTO(v.getId(), v.getAno(), v.getMesInicio(),
                MesUtil.referencia(v.getMesInicio(), v.getAno()), v.getValor(), v.getCriadoEm());
    }
}
