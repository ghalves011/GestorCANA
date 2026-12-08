package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.DespesaDTO;
import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO;
import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO.SubtotalTipoDespesaDTO;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
import br.com.cana.gestorcana_api.util.MesUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Relatório de despesas (RF17 mensal, RF18 por tipo, RF19 exportação).
 *
 * Período pelo mês/ano civil da data da despesa (RN09):
 *  - ano e mes  → o mês;
 *  - só o ano   → o ano inteiro;
 *  - nenhum     → geral (todas as despesas).
 * O tipo é opcional (nulo = todos). Todas as somas são feitas no banco (RNF02).
 */
@Service
@Transactional(readOnly = true)
public class RelatorioDespesaService {

    public static final String PERIODO_MES = "MES";
    public static final String PERIODO_ANO = "ANO";
    public static final String PERIODO_GERAL = "GERAL";

    static final String MSG_MES_SEM_ANO = "Informe o ano junto com o mês.";
    static final String MSG_MES_INVALIDO = "Mês inválido. Informe um mês de 1 a 12.";
    static final String MSG_ANO_INVALIDO = "Ano inválido. Informe um ano entre " + CaixaService.ANO_MINIMO
            + " e " + CaixaService.ANO_MAXIMO + ".";

    // "Geral": limites largos o bastante para qualquer data gravada, sem parâmetro nulo no SQL
    private static final LocalDate INICIO_GERAL = LocalDate.of(1900, 1, 1);
    private static final LocalDate FIM_GERAL = LocalDate.of(9999, 12, 31);

    private final DespesaRepository repository;

    public RelatorioDespesaService(DespesaRepository repository) {
        this.repository = repository;
    }

    public RelatorioDespesasDTO relatorio(Integer ano, Integer mes, TipoDespesa tipo) {
        validar(ano, mes);

        String periodo;
        String descricao;
        LocalDate inicio;
        LocalDate fim;
        if (ano == null) {
            periodo = PERIODO_GERAL;
            descricao = "Geral";
            inicio = INICIO_GERAL;
            fim = FIM_GERAL;
        } else if (mes == null) {
            periodo = PERIODO_ANO;
            descricao = String.valueOf(ano);
            inicio = LocalDate.of(ano, 1, 1);
            fim = LocalDate.of(ano, 12, 31);
        } else {
            periodo = PERIODO_MES;
            descricao = MesUtil.referencia(mes, ano);
            YearMonth ym = YearMonth.of(ano, mes);
            inicio = ym.atDay(1);
            fim = ym.atEndOfMonth();
        }

        Set<TipoDespesa> tipos = tipo == null ? EnumSet.allOf(TipoDespesa.class) : EnumSet.of(tipo);

        List<DespesaDTO> despesas = repository.findByDataBetweenAndTipoInOrderByDataAscIdAsc(inicio, fim, tipos)
                .stream().map(DespesaDTO::de).toList();

        List<SubtotalTipoDespesaDTO> subtotais = new ArrayList<>();
        for (Object[] linha : repository.somarPorTipoEntre(inicio, fim, tipos)) {
            TipoDespesa t = (TipoDespesa) linha[0];
            long quantidade = ((Number) linha[1]).longValue();
            subtotais.add(new SubtotalTipoDespesaDTO(t, t.getRotulo(), quantidade, dinheiro((BigDecimal) linha[2])));
        }
        // Do maior para o menor; no empate, pelo rótulo
        subtotais.sort(Comparator.comparing(SubtotalTipoDespesaDTO::total).reversed()
                .thenComparing(SubtotalTipoDespesaDTO::tipoRotulo));

        BigDecimal total = dinheiro(repository.somarTotalEntrePorTipos(inicio, fim, tipos));

        return new RelatorioDespesasDTO(periodo, ano, mes, descricao, tipo, tipo != null ? tipo.getRotulo() : null,
                despesas, subtotais, despesas.size(), total);
    }

    /** Parte do nome do arquivo: "2026-11", "2026" ou "geral". */
    public static String sufixoArquivo(RelatorioDespesasDTO r) {
        return switch (r.periodo()) {
            case PERIODO_MES -> String.format("%04d-%02d", r.ano(), r.mes());
            case PERIODO_ANO -> String.valueOf(r.ano());
            default -> "geral";
        };
    }

    private static void validar(Integer ano, Integer mes) {
        if (mes != null && ano == null) {
            throw new ValidacaoException(Map.of("ano", MSG_MES_SEM_ANO));
        }
        if (ano != null && (ano < CaixaService.ANO_MINIMO || ano > CaixaService.ANO_MAXIMO)) {
            throw new ValidacaoException(Map.of("ano", MSG_ANO_INVALIDO));
        }
        if (mes != null && (mes < 1 || mes > 12)) {
            throw new ValidacaoException(Map.of("mes", MSG_MES_INVALIDO));
        }
    }

    /** Sempre 2 casas (a soma do banco pode vir com outra escala). */
    private static BigDecimal dinheiro(BigDecimal valor) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(2, RoundingMode.HALF_EVEN);
    }
}
