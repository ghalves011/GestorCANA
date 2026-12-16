package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.PreviaReajusteDTO;
import br.com.cana.gestorcana_api.dto.ValorMensalidadeDTO;
import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.entity.ValorMensalidade;
import br.com.cana.gestorcana_api.exception.DescontosAConfirmarException;
import br.com.cana.gestorcana_api.exception.RegraNegocioException;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.repository.ValorMensalidadeRepository;
import br.com.cana.gestorcana_api.util.MesUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Valor da mensalidade com vigência (V7) e reajuste.
 *
 * A regra do valor de um mês fica SÓ em valorVigente: todo lote (gerar-lote e o lote do
 * cadastro, RF30) pega a mensalidade dali. Não existe valor padrão escondido no código.
 *
 * O reajuste altera só contribuições PENDENTE do ano escolhido, do mês de início até
 * dezembro (ou até o mês anterior à próxima vigência do mesmo ano). PAGO, D.M e os anos
 * seguintes já gerados não mudam.
 */
@Service
public class MensalidadeService {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");

    static final int ANO_MINIMO = 2000;
    static final int ANO_MAXIMO = 2100;
    /** Maior valor que cabe em numeric(10,2). */
    private static final BigDecimal VALOR_MAXIMO = new BigDecimal("99999999.99");

    static final String MSG_ANO_INVALIDO = "Ano inválido. Informe um ano entre " + ANO_MINIMO + " e " + ANO_MAXIMO + ".";
    static final String MSG_MES_INVALIDO = "O mês de início deve estar entre 1 e 12.";
    static final String MSG_VALOR_AUSENTE = "Informe o novo valor da mensalidade.";
    static final String MSG_VALOR_INVALIDO = "O valor da mensalidade deve ser maior que zero.";
    static final String MSG_VALOR_ALTO = "Valor da mensalidade alto demais.";

    private final ValorMensalidadeRepository valorMensalidadeRepository;
    private final ContribuicaoRepository contribuicaoRepository;
    private final JogadorRepository jogadorRepository;
    private final RegraTemporada regraTemporada;

    public MensalidadeService(ValorMensalidadeRepository valorMensalidadeRepository,
                              ContribuicaoRepository contribuicaoRepository,
                              JogadorRepository jogadorRepository,
                              RegraTemporada regraTemporada) {
        this.valorMensalidadeRepository = valorMensalidadeRepository;
        this.contribuicaoRepository = contribuicaoRepository;
        this.jogadorRepository = jogadorRepository;
        this.regraTemporada = regraTemporada;
    }

    // --- Valor vigente (a regra, num lugar só) ---

    /**
     * Mensalidade do mês: o valor da vigência mais recente com (ano, mes_inicio) <= (ano, mes),
     * inclusive de anos anteriores (um reajuste em julho/2026 vale para janeiro/2027).
     * Sem nenhuma vigência até ali: RegraNegocioException com mensagem clara. Nunca um padrão.
     */
    public BigDecimal valorVigente(int ano, int mes) {
        return vigencia(ano, mes)
                .map(ValorMensalidade::getValor)
                .orElseThrow(() -> new RegraNegocioException(mensagemSemValor(ano, mes)));
    }

    /** A vigência que vale no mês, se houver (usada pelo valorVigente e pelo GET /mensalidade/vigente). */
    public Optional<ValorMensalidade> vigencia(int ano, int mes) {
        validarMes(mes);
        return valorMensalidadeRepository.buscarVigente(ano, mes);
    }

    private String mensagemSemValor(int ano, int mes) {
        String texto = "Não há valor de mensalidade cadastrado para " + MesUtil.referencia(mes, ano) + ".";
        List<ValorMensalidade> todas = valorMensalidadeRepository.findAllByOrderByAnoAscMesInicioAsc();
        if (!todas.isEmpty()) {
            ValorMensalidade primeira = todas.get(0);
            texto += " O primeiro valor cadastrado vale a partir de "
                    + MesUtil.referencia(primeira.getMesInicio(), primeira.getAno()) + ".";
        }
        return texto;
    }

    /** Todas as vigências, da mais antiga para a mais recente. */
    public List<ValorMensalidadeDTO> listar() {
        return valorMensalidadeRepository.findAllByOrderByAnoAscMesInicioAsc().stream()
                .map(ValorMensalidadeDTO::de)
                .toList();
    }

    // --- Reajuste ---

    /** Prévia: calcula exatamente o que o reajuste gravaria, sem gravar nada. */
    @Transactional(readOnly = true)
    public PreviaReajusteDTO previa(Integer ano, Integer mesInicio, BigDecimal valor) {
        BigDecimal novo = validar(ano, mesInicio, valor);
        regraTemporada.exigirAnoNaoEncerrado(ano);
        return calcular(ano, mesInicio, novo).previa();
    }

    /**
     * Grava a vigência (ou troca o valor da que já existe em ano/mesInicio) e atualiza a
     * mensalidade das contribuições PENDENTE do período, tudo numa transação.
     * Desconto igual ou maior que o novo valor: limitado ao novo valor e o mês quita (RN21);
     * só com confirmarDescontos = true, senão DescontosAConfirmarException (409) sem gravar nada.
     */
    @Transactional
    public PreviaReajusteDTO reajustar(Integer ano, Integer mesInicio, BigDecimal valor, boolean confirmarDescontos) {
        BigDecimal novo = validar(ano, mesInicio, valor);
        regraTemporada.exigirAnoNaoEncerrado(ano);

        Calculo calculo = calcular(ano, mesInicio, novo);
        List<PreviaReajusteDTO.QuitadoPorDesconto> quitados = calculo.previa().quitadosPorDesconto();
        if (!quitados.isEmpty() && !confirmarDescontos) {
            throw new DescontosAConfirmarException(textoQuitados(quitados.size())
                    + " Confirme os descontos para aplicar o reajuste.", quitados);
        }

        ValorMensalidade vigencia = valorMensalidadeRepository.findByAnoAndMesInicio(ano, mesInicio)
                .orElseGet(() -> {
                    ValorMensalidade v = new ValorMensalidade();
                    v.setAno(ano);
                    v.setMesInicio(mesInicio);
                    return v;
                });
        vigencia.setValor(novo);
        valorMensalidadeRepository.save(vigencia);

        LocalDate hoje = LocalDate.now(FUSO_BRASIL);
        for (Contribuicao c : calculo.alteradas()) {
            c.setMensalidade(novo);
            if (quitaPorDesconto(c.getDesconto(), novo)) {
                // RN21: desconto limitado à mensalidade = desconto de 100%, o mês quita com R$ 0,00
                c.setDesconto(novo);
                c.setSituacao(SituacaoContribuicao.PAGO);
                c.setValor(c.getValorDevido());
                c.setDataPagamento(hoje);
            } else {
                // RN19: o "valor" de um mês PENDENTE é a mensalidade cheia
                c.setValor(novo);
            }
        }
        contribuicaoRepository.saveAll(calculo.alteradas());
        contribuicaoRepository.flush();
        return calculo.previa();
    }

    /** Desconto que fica igual ou maior que a nova mensalidade (o devido iria a zero). */
    private static boolean quitaPorDesconto(BigDecimal desconto, BigDecimal novo) {
        return desconto != null && desconto.signum() > 0 && desconto.compareTo(novo) >= 0;
    }

    private record Calculo(PreviaReajusteDTO previa, List<Contribuicao> alteradas) {
    }

    private Calculo calcular(int ano, int mesInicio, BigDecimal novo) {
        Optional<ValorMensalidade> existente = valorMensalidadeRepository.findByAnoAndMesInicio(ano, mesInicio);
        // Uma vigência mais adiante no mesmo ano continua valendo a partir do mês dela
        int mesFim = valorMensalidadeRepository.buscarProximaNoAno(ano, mesInicio)
                .map(v -> v.getMesInicio() - 1)
                .orElse(12);

        List<Contribuicao> alteradas = contribuicaoRepository.listarPendentesDoPeriodo(ano, mesInicio, mesFim)
                .stream()
                .filter(c -> c.getMensalidade() == null || c.getMensalidade().compareTo(novo) != 0)
                .toList();

        Set<Integer> idsJogadores = alteradas.stream().map(Contribuicao::getJogadorId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Integer, String> nomes = new HashMap<>();
        for (Jogador j : jogadorRepository.findAllById(idsJogadores)) {
            nomes.put(j.getId(), nomeExibir(j));
        }

        Map<BigDecimal, Integer> porValor = new TreeMap<>();
        List<PreviaReajusteDTO.QuitadoPorDesconto> quitados = new ArrayList<>();
        for (Contribuicao c : alteradas) {
            BigDecimal anterior = c.getMensalidade() == null ? null : c.getMensalidade().setScale(2, RoundingMode.HALF_UP);
            if (anterior != null) {
                porValor.merge(anterior, 1, Integer::sum);
            }
            if (quitaPorDesconto(c.getDesconto(), novo)) {
                quitados.add(new PreviaReajusteDTO.QuitadoPorDesconto(c.getJogadorId(),
                        nomes.getOrDefault(c.getJogadorId(), "Jogador " + c.getJogadorId()),
                        c.getMes(), MesUtil.referencia(c.getMes(), c.getAno()),
                        anterior, c.getDesconto(), novo));
            }
        }
        quitados.sort(Comparator.comparing(PreviaReajusteDTO.QuitadoPorDesconto::jogador, String.CASE_INSENSITIVE_ORDER)
                .thenComparingInt(PreviaReajusteDTO.QuitadoPorDesconto::mes));
        List<PreviaReajusteDTO.ValorAnterior> valoresAnteriores = porValor.entrySet().stream()
                .map(e -> new PreviaReajusteDTO.ValorAnterior(e.getKey(), e.getValue()))
                .toList();

        long anosSeguintes = contribuicaoRepository.countByAnoGreaterThanAndSituacao(ano, SituacaoContribuicao.PENDENTE);

        String resumo = resumo(ano, mesInicio, mesFim, novo, alteradas.size(), idsJogadores.size(),
                valoresAnteriores, quitados.size(), anosSeguintes);
        PreviaReajusteDTO previa = new PreviaReajusteDTO(ano, mesInicio, mesFim, novo, existente.isPresent(),
                alteradas.size(), idsJogadores.size(), valoresAnteriores, quitados, anosSeguintes, resumo);
        return new Calculo(previa, alteradas);
    }

    /** "3 meses pendentes de 2 jogadores passarão de R$ 50,00 para R$ 60,00 a partir de julho/2026." */
    private static String resumo(int ano, int mesInicio, int mesFim, BigDecimal novo, int meses, int jogadores,
                                 List<PreviaReajusteDTO.ValorAnterior> anteriores, int quitados, long anosSeguintes) {
        String apartir = "a partir de " + MesUtil.referencia(mesInicio, ano).toLowerCase(Locale.ROOT);
        String ate = mesFim < 12
                ? " (até " + MesUtil.referencia(mesFim, ano).toLowerCase(Locale.ROOT)
                        + "; depois vale a vigência seguinte já cadastrada)"
                : "";
        StringBuilder sb = new StringBuilder();
        if (meses == 0) {
            sb.append("Nenhum mês pendente muda de valor. Só a vigência de ")
                    .append(ContribuicaoService.formatarMoeda(novo)).append(' ').append(apartir)
                    .append(" será gravada.");
        } else {
            String de = anteriores.stream().map(v -> ContribuicaoService.formatarMoeda(v.valor()))
                    .collect(Collectors.joining(" e "));
            sb.append(meses).append(meses == 1 ? " mês pendente de " : " meses pendentes de ")
                    .append(jogadores).append(jogadores == 1 ? " jogador " : " jogadores ")
                    .append(meses == 1 ? "passará" : "passarão")
                    .append(" de ").append(de)
                    .append(" para ").append(ContribuicaoService.formatarMoeda(novo))
                    .append(' ').append(apartir).append(ate).append('.');
        }
        if (quitados > 0) {
            sb.append(' ').append(textoQuitados(quitados));
        }
        if (anosSeguintes > 0) {
            sb.append(' ').append(anosSeguintes)
                    .append(anosSeguintes == 1 ? " mês pendente de ano seguinte já gerado não será alterado."
                            : " meses pendentes de anos seguintes já gerados não serão alterados.");
        }
        return sb.toString();
    }

    private static String textoQuitados(int quitados) {
        return quitados == 1 ? "1 mês ficará quitado por desconto." : quitados + " meses ficarão quitados por desconto.";
    }

    // --- Validação ---

    private static BigDecimal validar(Integer ano, Integer mesInicio, BigDecimal valor) {
        Map<String, String> erros = new LinkedHashMap<>();
        if (ano == null || ano < ANO_MINIMO || ano > ANO_MAXIMO) {
            erros.put("ano", MSG_ANO_INVALIDO);
        }
        if (mesInicio == null || mesInicio < 1 || mesInicio > 12) {
            erros.put("mesInicio", MSG_MES_INVALIDO);
        }
        BigDecimal novo = null;
        if (valor == null) {
            erros.put("valor", MSG_VALOR_AUSENTE);
        } else {
            novo = valor.setScale(2, RoundingMode.HALF_UP);
            if (novo.signum() <= 0) {
                erros.put("valor", MSG_VALOR_INVALIDO);
            } else if (novo.compareTo(VALOR_MAXIMO) > 0) {
                erros.put("valor", MSG_VALOR_ALTO);
            }
        }
        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
        return novo;
    }

    private static void validarMes(int mes) {
        if (mes < 1 || mes > 12) {
            throw new ValidacaoException(Map.of("mes", "Mês inválido. Informe um mês de 1 a 12."));
        }
    }

    private static String nomeExibir(Jogador j) {
        return (j.getApelido() != null && !j.getApelido().trim().isEmpty())
                ? j.getApelido().trim()
                : (j.getNome() != null ? j.getNome().trim() : "Jogador " + j.getId());
    }
}
