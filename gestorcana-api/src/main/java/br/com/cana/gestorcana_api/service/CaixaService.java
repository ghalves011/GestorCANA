package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.MesCaixaDTO;
import br.com.cana.gestorcana_api.dto.PrestacaoContasDTO;
import br.com.cana.gestorcana_api.dto.PrestacaoContasDTO.ItemDespesaPrestacaoDTO;
import br.com.cana.gestorcana_api.dto.ResumoCaixaDTO;
import br.com.cana.gestorcana_api.dto.SaldoCaixaDTO;
import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import br.com.cana.gestorcana_api.util.RegraJogador;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Caixa da associação: saldo (RF20, RN10), resumo anual (RF21) e prestação de contas (RF31, RN22, RN23).
 *
 * Todas as somas são feitas no banco (RNF02) e o dinheiro é sempre BigDecimal (RNF11).
 * Entradas: contam no mês de referência da mensalidade (mes/ano da contribuição), não na
 * data do pagamento (ver ContribuicaoRepository). Saídas: contam no mês da data da despesa.
 */
@Service
@Transactional(readOnly = true)
public class CaixaService {

    // O container roda em UTC: o "mês atual" é sempre o de Brasília (mesmo motivo do DespesaService).
    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final Locale PT_BR = Locale.of("pt", "BR");

    static final int ANO_MINIMO = 2000;
    static final int ANO_MAXIMO = 2100;

    static final String MSG_ANO_INVALIDO = "Ano inválido. Informe um ano entre " + ANO_MINIMO + " e " + ANO_MAXIMO + ".";
    static final String MSG_MES_INVALIDO = "Mês inválido. Informe um mês de 1 a 12.";
    static final String MSG_MES_NAO_FINALIZADO =
            "A prestação de contas só pode ser gerada para meses já finalizados (anteriores ao mês atual).";

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final ContribuicaoRepository contribuicaoRepository;
    private final DespesaRepository despesaRepository;
    private final JogadorRepository jogadorRepository;
    private final RegraCobranca regraCobranca;
    private final Clock relogio;

    @Autowired
    public CaixaService(ContribuicaoRepository contribuicaoRepository, DespesaRepository despesaRepository,
                        JogadorRepository jogadorRepository, RegraCobranca regraCobranca) {
        this(contribuicaoRepository, despesaRepository, jogadorRepository, regraCobranca, Clock.system(FUSO_BRASIL));
    }

    // Usado nos testes para fixar o "agora".
    CaixaService(ContribuicaoRepository contribuicaoRepository, DespesaRepository despesaRepository,
                 JogadorRepository jogadorRepository, RegraCobranca regraCobranca, Clock relogio) {
        this.contribuicaoRepository = contribuicaoRepository;
        this.despesaRepository = despesaRepository;
        this.jogadorRepository = jogadorRepository;
        this.regraCobranca = regraCobranca;
        this.relogio = relogio;
    }

    /** Mês atual no Brasil, qualquer que seja o fuso do servidor. */
    YearMonth mesAtual() {
        return YearMonth.from(LocalDate.ofInstant(relogio.instant(), FUSO_BRASIL));
    }

    // --- Saldo (RF20, RN10) ---

    /** Saldo acumulado desde o início, em todas as temporadas. Pode ser negativo. */
    public SaldoCaixaDTO saldo() {
        BigDecimal entradas = dinheiro(contribuicaoRepository.somarEntradas());
        BigDecimal saidas = dinheiro(despesaRepository.somarTotal());
        BigDecimal saldo = entradas.subtract(saidas);
        return new SaldoCaixaDTO(entradas, saidas, saldo, saldo.signum() < 0);
    }

    // --- Resumo anual (RF21) ---

    /**
     * Os 12 meses do ano: entradas, saídas, saldo do mês e saldo acumulado até o fim de cada mês
     * (desde o início de tudo), mais o total do ano.
     */
    public ResumoCaixaDTO resumo(int ano) {
        validarAno(ano);

        BigDecimal saldoAnterior = dinheiro(contribuicaoRepository.somarEntradasAntesDoAno(ano))
                .subtract(dinheiro(despesaRepository.somarTotalAntesDe(LocalDate.of(ano, 1, 1))));

        BigDecimal[] entradas = porMes(contribuicaoRepository.somarEntradasPorMes(ano));
        BigDecimal[] saidas = porMes(despesaRepository.somarTotalPorMes(ano));

        List<MesCaixaDTO> meses = new ArrayList<>(12);
        BigDecimal acumulado = saldoAnterior;
        BigDecimal totalEntradas = ZERO;
        BigDecimal totalSaidas = ZERO;
        for (int mes = 1; mes <= 12; mes++) {
            BigDecimal saldoMes = entradas[mes].subtract(saidas[mes]);
            acumulado = acumulado.add(saldoMes);
            totalEntradas = totalEntradas.add(entradas[mes]);
            totalSaidas = totalSaidas.add(saidas[mes]);
            meses.add(new MesCaixaDTO(mes, nomeMes(mes, true), entradas[mes], saidas[mes], saldoMes, acumulado));
        }

        BigDecimal saldoAno = totalEntradas.subtract(totalSaidas);
        return new ResumoCaixaDTO(ano, saldoAnterior, meses, totalEntradas, totalSaidas, saldoAno, acumulado);
    }

    // --- Prestação de contas (RF31, RN22, RN23) ---

    /**
     * Contagens do mês de referência e despesas do mês, com o texto pronto para o WhatsApp.
     * Só para meses já finalizados (anteriores ao mês atual em São Paulo).
     */
    public PrestacaoContasDTO prestacaoContas(int ano, int mes) {
        validarAno(ano);
        if (mes < 1 || mes > 12) {
            throw new ValidacaoException(Map.of("mes", MSG_MES_INVALIDO));
        }
        YearMonth referencia = YearMonth.of(ano, mes);
        if (!referencia.isBefore(mesAtual())) {
            throw new ValidacaoException(Map.of("mes", MSG_MES_NAO_FINALIZADO));
        }

        // Contagens: só jogadores ativos com contribuição gerada para o mês, sem goleiros e avulsos
        // e sem os meses anteriores ao início da cobrança do jogador (RegraCobranca)
        long adimplentes = 0;
        long inadimplentes = 0;
        long dm = 0;
        List<Integer> idsIsentos = RegraJogador.idsIsentosMensalidade(jogadorRepository.findAll());
        for (Object[] linha : contribuicaoRepository.contarSituacoesDoMes(ano, mes, idsIsentos,
                regraCobranca.inicioCobrancaEmMeses())) {
            SituacaoContribuicao situacao = (SituacaoContribuicao) linha[0];
            long quantidade = ((Number) linha[1]).longValue();
            switch (situacao) {
                case PAGO -> adimplentes += quantidade; // inclui o desconto de 100% (PAGO com R$ 0,00)
                case PENDENTE -> inadimplentes += quantidade;
                case DM -> dm += quantidade;
            }
        }

        // Despesas do mês, pela data da despesa, em ordem de data
        LocalDate inicio = referencia.atDay(1);
        LocalDate fim = referencia.atEndOfMonth();
        List<ItemDespesaPrestacaoDTO> despesas = new ArrayList<>();
        for (Despesa d : despesaRepository.findByDataBetweenOrderByDataAscIdAsc(inicio, fim)) {
            despesas.add(new ItemDespesaPrestacaoDTO(d.getNome(), d.getQuantidade(), d.calcularTotal()));
        }
        BigDecimal totalDespesas = dinheiro(despesaRepository.somarTotalEntre(inicio, fim));

        String texto = montarTexto(ano, mes, adimplentes, inadimplentes, dm, despesas, totalDespesas);
        return new PrestacaoContasDTO(ano, mes, nomeMes(mes, true) + "/" + ano,
                adimplentes, inadimplentes, dm, despesas, totalDespesas, texto);
    }

    /**
     * O texto da prestação de contas, num lugar só (desktop e mobile mostram exatamente este).
     * Não leva o saldo nem o total arrecadado (RN22). A linha do D.M só aparece se houver D.M.
     */
    static String montarTexto(int ano, int mes, long adimplentes, long inadimplentes, long dm,
                              List<ItemDespesaPrestacaoDTO> despesas, BigDecimal totalDespesas) {
        StringBuilder sb = new StringBuilder();
        sb.append("*Prestação de Contas – ").append(nomeMes(mes, true)).append('/').append(ano).append("* 🔵🔴\n");
        sb.append('\n');
        sb.append("Informamos a prestação de contas referente ao mês de ").append(nomeMes(mes, false)).append(":\n");
        sb.append('\n');
        sb.append("👥 *Associados*\n");
        sb.append("✅ Adimplentes: ").append(adimplentes).append('\n');
        sb.append("❌ Inadimplentes: ").append(inadimplentes).append('\n');
        if (dm > 0) {
            sb.append("🩹 D.M: ").append(dm).append('\n');
        }
        sb.append('\n');
        sb.append("💸 *Despesas*\n");
        if (despesas == null || despesas.isEmpty()) {
            sb.append("Nenhuma despesa registrada no mês.\n");
        } else {
            for (ItemDespesaPrestacaoDTO d : despesas) {
                sb.append("• ").append(d.nome() == null ? "" : d.nome().trim());
                if (d.quantidade() > 1) {
                    sb.append(" (").append(d.quantidade()).append(" un.)");
                }
                sb.append(": ").append(formatarMoeda(d.total())).append('\n');
            }
        }
        sb.append("💰 *Total de despesas: ").append(formatarMoeda(totalDespesas)).append("*\n");
        sb.append('\n');
        sb.append("🤝 Reforçamos a importância da contribuição de todos os associados para mantermos ")
                .append("as despesas em dia e garantirmos a conservação do nosso campo.\n");
        sb.append('\n');
        sb.append("Atenciosamente,\n");
        sb.append("*Diretoria*");
        return sb.toString();
    }

    // --- Apoio ---

    private static void validarAno(int ano) {
        if (ano < ANO_MINIMO || ano > ANO_MAXIMO) {
            throw new ValidacaoException(Map.of("ano", MSG_ANO_INVALIDO));
        }
    }

    /** Linhas [mes, soma] do banco num vetor indexado pelo mês (1 a 12); meses ausentes = 0,00. */
    private static BigDecimal[] porMes(List<Object[]> linhas) {
        BigDecimal[] valores = new BigDecimal[13];
        java.util.Arrays.fill(valores, ZERO);
        if (linhas != null) {
            for (Object[] linha : linhas) {
                int mes = ((Number) linha[0]).intValue();
                if (mes >= 1 && mes <= 12) {
                    valores[mes] = dinheiro(paraBigDecimal(linha[1]));
                }
            }
        }
        return valores;
    }

    private static BigDecimal paraBigDecimal(Object valor) {
        if (valor == null) {
            return BigDecimal.ZERO;
        }
        if (valor instanceof BigDecimal b) {
            return b;
        }
        return new BigDecimal(valor.toString());
    }

    /** Sempre 2 casas (as somas do banco podem vir com escala diferente, ex.: 0 ou 100.0000). */
    private static BigDecimal dinheiro(BigDecimal valor) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(2, RoundingMode.HALF_EVEN);
    }

    /** "Novembro" (maiúscula) ou "novembro" (minúscula). */
    static String nomeMes(int mes, boolean maiuscula) {
        String nome = Month.of(mes).getDisplayName(TextStyle.FULL, PT_BR).toLowerCase(PT_BR);
        return maiuscula ? nome.substring(0, 1).toUpperCase(PT_BR) + nome.substring(1) : nome;
    }

    /** "R$ 1.060,00", com espaço comum (não o espaço especial do NumberFormat). */
    static String formatarMoeda(BigDecimal valor) {
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(PT_BR));
        df.setRoundingMode(RoundingMode.HALF_EVEN);
        BigDecimal v = valor != null ? valor : BigDecimal.ZERO;
        return (v.signum() < 0 ? "-R$ " : "R$ ") + df.format(v.abs());
    }
}
