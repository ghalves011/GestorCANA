package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.LinhaContribuicaoDTO;
import br.com.cana.gestorcana_api.dto.MesContribuicaoDTO;
import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.exception.RecursoNaoEncontradoException;
import br.com.cana.gestorcana_api.exception.RegraNegocioException;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.util.MesUtil;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import br.com.cana.gestorcana_api.util.RegraJogador;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
public class ContribuicaoService {

    // O servidor (container Docker) roda em UTC por padrão; sem isso, "hoje" no
    // fuso do servidor pode já estar um dia (ou mês) à frente do horário real do
    // Brasil à noite, cobrando o mês seguinte antes da hora.
    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");

    static final String MSG_SEM_REGISTRO = "Não existe cobrança para este mês. Gere o lote do ano primeiro.";
    static final String MSG_SEM_LOTE =
            "Lote não gerado para este jogador. Gere o lote antes de registrar o pagamento.";
    static final String MSG_DESCONTO_SO_PENDENTE = "Desconto só pode ser aplicado em mês pendente.";
    static final String MSG_DM_SO_PENDENTE =
            "D.M só pode ser marcado em mês pendente. Estorne o pagamento antes.";
    static final String MSG_JA_EM_DM = "Este mês já está em D.M.";
    static final String MSG_NAO_ESTA_EM_DM = "Este mês não está em D.M.";
    static final String MSG_PAGAMENTO_EM_DM = "Este mês está em D.M e não recebe pagamento. Remova o D.M antes.";

    @Autowired
    private ContribuicaoRepository contribuicaoRepository;

    @Autowired
    private JogadorRepository jogadorRepository;

    // A mensalidade de todo lote vem daqui (valorVigente); não há valor fixo neste service.
    @Autowired
    private MensalidadeService mensalidadeService;

    // Início da cobrança de cada jogador: max(admissão, início do controle financeiro)
    @Autowired
    private RegraCobranca regraCobranca;

    public ContribuicaoService() {
    }

    /** Sem a mensalidade: só para pagamento, estorno, D.M e desconto (os lotes precisam dela). */
    public ContribuicaoService(ContribuicaoRepository contribuicaoRepository, JogadorRepository jogadorRepository,
                               RegraCobranca regraCobranca) {
        this.contribuicaoRepository = contribuicaoRepository;
        this.jogadorRepository = jogadorRepository;
        this.regraCobranca = regraCobranca;
    }

    public ContribuicaoService(ContribuicaoRepository contribuicaoRepository, JogadorRepository jogadorRepository,
                               MensalidadeService mensalidadeService, RegraCobranca regraCobranca) {
        this(contribuicaoRepository, jogadorRepository, regraCobranca);
        this.mensalidadeService = mensalidadeService;
    }

    public String gerarCobranca(Contribuicao c) {
        if (c == null || c.getMes() == null || c.getMes() < 1 || c.getMes() > 12) {
            return "Mês inválido.";
        }
        if (c.getValor() == null || c.getValor().compareTo(BigDecimal.ZERO) <= 0) {
            return "Valor inválido.";
        }

        Optional<Contribuicao> opt = contribuicaoRepository.findByJogadorIdAndMesAndAno(c.getJogadorId(), c.getMes(),
                c.getAno());
        if (opt.isPresent() && opt.get().getSituacaoEfetiva() != SituacaoContribuicao.PENDENTE) {
            return "Já existe cobrança para este período.";
        }

        contribuicaoRepository.save(c);
        return "OK";
    }

    /**
     * Gera os meses pendentes do ano para os jogadores ativos, a partir do início da cobrança
     * de cada um (RegraCobranca: max(admissão, início do controle financeiro); início em ano
     * anterior = janeiro a dezembro; em ano futuro = nenhum mês).
     * Ano anterior ao início do controle financeiro: RegraNegocioException, nada é gravado
     * (não existe lote desse ano, e um "OK" vazio esconderia isso).
     * Isentos (goleiros e avulsos, RegraJogador) não recebem lote. Meses que já existem não são tocados.
     * A mensalidade de cada mês é a vigente naquele mês (MensalidadeService.valorVigente), então um
     * mesmo ano pode ter dois valores. Mês sem valor cadastrado: RegraNegocioException, nada é gravado.
     */
    public String gerarLoteAnual(int ano) {
        if (regraCobranca.anoAntesDoInicio(ano)) {
            throw new RegraNegocioException(mensagemAnoAntesDoInicio(ano));
        }
        List<Jogador> jogadores = jogadorRepository.findAll().stream()
                .filter(Jogador::getAtivo)
                .filter(RegraJogador::participaDasContribuicoes)
                .collect(java.util.stream.Collectors.toList());
        if (jogadores == null || jogadores.isEmpty()) {
            return "Nenhum jogador cadastrado para gerar o lote.";
        }

        // Busca todas as cobranças existentes do ano em 1 única query
        List<Contribuicao> jaExistem = contribuicaoRepository.findByAno(ano);

        // Cria um mapa rápido na memória para não bater no banco a cada loop
        java.util.Set<String> chavesExistentes = new java.util.HashSet<>();
        for (Contribuicao c : jaExistem) {
            chavesExistentes.add(c.getJogadorId() + "-" + c.getMes());
        }

        Map<Integer, BigDecimal> mensalidadePorMes = new HashMap<>();
        List<Contribuicao> loteNovos = new java.util.ArrayList<>();
        for (Jogador jogador : jogadores) {
            for (int mes = regraCobranca.primeiroMes(ano, jogador); mes <= 12; mes++) {
                // Se a chave não existir, adiciona na lista de lote
                if (!chavesExistentes.contains(jogador.getId() + "-" + mes)) {
                    loteNovos.add(mesPendente(jogador.getId(), mes, ano, mensalidadeDoMes(mensalidadePorMes, ano, mes)));
                }
            }
        }

        // Salva tudo de uma vez só! (Demora 1 segundo no máximo)
        if (!loteNovos.isEmpty()) {
            contribuicaoRepository.saveAll(loteNovos);
            return "OK";
        }

        return "Nenhuma nova cobrança precisou ser gerada (todas já existem).";
    }

    /**
     * Lote de um jogador só (RF30): meses PENDENTE de mesInicial até dezembro do ano,
     * cada um com a mensalidade vigente naquele mês (MensalidadeService.valorVigente).
     * Mesmas regras do lote anual: isentos (RegraJogador) não recebem e meses que já
     * existem não são tocados (o índice único ano/mes/jogador_id segura o resto).
     * Entra na transação de quem chama: se falhar, o cadastro do jogador também volta.
     *
     * @return os meses criados, em ordem (vazio se nada precisou ser gerado)
     */
    @Transactional
    public List<Integer> gerarLoteDoJogador(Jogador jogador, int ano, int mesInicial) {
        if (jogador == null || jogador.getId() == null || !RegraJogador.participaDasContribuicoes(jogador)) {
            return List.of();
        }
        Set<Integer> mesesExistentes = new HashSet<>();
        for (Contribuicao c : contribuicaoRepository.findByJogadorIdAndAno(jogador.getId(), ano)) {
            mesesExistentes.add(c.getMes());
        }

        List<Integer> criados = new ArrayList<>();
        List<Contribuicao> novos = new ArrayList<>();
        Map<Integer, BigDecimal> mensalidadePorMes = new HashMap<>();
        for (int mes = Math.max(1, mesInicial); mes <= 12; mes++) {
            if (!mesesExistentes.contains(mes)) {
                novos.add(mesPendente(jogador.getId(), mes, ano, mensalidadeDoMes(mensalidadePorMes, ano, mes)));
                criados.add(mes);
            }
        }
        if (!novos.isEmpty()) {
            contribuicaoRepository.saveAll(novos);
            // Grava já: uma violação do índice único aparece aqui, dentro da transação
            contribuicaoRepository.flush();
        }
        return criados;
    }

    /** Mensalidade vigente do mês, consultada uma vez por mês em cada lote. */
    private BigDecimal mensalidadeDoMes(Map<Integer, BigDecimal> cache, int ano, int mes) {
        return cache.computeIfAbsent(mes, m -> mensalidadeService.valorVigente(ano, m));
    }

    /** "A cobrança começa em Janeiro/2026: não há lote de mensalidades para 2025." */
    private String mensagemAnoAntesDoInicio(int ano) {
        LocalDate inicio = regraCobranca.inicioControleFinanceiro();
        return "A cobrança começa em " + MesUtil.referencia(inicio.getMonthValue(), inicio.getYear())
                + ": não há lote de mensalidades para " + ano + ".";
    }

    /**
     * Registra o pagamento do mês (RF29).
     * Só paga mês que já existe: sem a contribuição do jogador/mês/ano responde 409
     * pedindo o lote, sem gravar nada (antes criava a linha, ou dizia OK sem gravar).
     * Grava o valor devido (mensalidade - desconto) calculado aqui; o "valor" que os
     * clientes ainda mandam é ignorado. Mês em D.M não recebe pagamento (409).
     */
    @Transactional
    public String registrarPagamento(int jogadorId, int mes, int ano) {
        Contribuicao c = contribuicaoRepository.findByJogadorIdAndMesAndAno(jogadorId, mes, ano)
                .orElseThrow(() -> new RegraNegocioException(MSG_SEM_LOTE));
        if (c.getSituacaoEfetiva() == SituacaoContribuicao.DM) {
            throw new RegraNegocioException(MSG_PAGAMENTO_EM_DM);
        }

        quitar(c);
        contribuicaoRepository.save(c);

        // Atualiza a flag mensalidadeEmDia do Jogador
        Optional<Jogador> jOpt = jogadorRepository.findById(jogadorId);
        if (jOpt.isPresent()) {
            Jogador j = jOpt.get();
            j.setMensalidadeEmDia(true);
            jogadorRepository.save(j);
        }

        return "OK";
    }

    public boolean podeJogar(int jogadorId) {
        Optional<Jogador> jOpt = jogadorRepository.findById(jogadorId);
        if (jOpt.isPresent()) {
            Jogador j = jOpt.get();
            if (Boolean.TRUE.equals(j.getEstaSuspenso()))
                return false; // Barrado por suspensão de cartões!

            // Goleiros e avulsos são isentos de mensalidade (RegraJogador): cadastro
            // (e não estar suspenso) já basta para poderem ser escalados.
            if (RegraJogador.isentoMensalidade(j))
                return true;

            java.time.LocalDate hoje = java.time.LocalDate.now(FUSO_BRASIL);
            int mesAtual = hoje.getMonthValue();
            int anoAtual = hoje.getYear();

            // Só meses cobráveis contam: a partir do início da cobrança do jogador (RegraCobranca)
            int primeiroMesCobravel = regraCobranca.primeiroMes(anoAtual, j);

            // O jogador tem até o dia 10 de cada mês pra pagar: até lá, o mês corrente
            // ainda não é exigido — só entra na varredura a partir do dia 11.
            int ultimoMesExigido = (hoje.getDayOfMonth() <= 10) ? mesAtual - 1 : mesAtual;

            List<Contribuicao> cobrancas = contribuicaoRepository.findByAno(anoAtual);

            // Meses que NÃO são dívida: pagos, em D.M (RN20) ou com desconto de 100% (RN21)
            boolean[] mesesQuitados = new boolean[13];
            for (Contribuicao c : cobrancas) {
                if (c.getJogadorId().equals(jogadorId) && !c.isDivida()) {
                    mesesQuitados[c.getMes()] = true;
                }
            }

            // Varredura estrita: Tem algum buraco entre o início da cobrança e o último mês exigido?
            for (int m = primeiroMesCobravel; m <= ultimoMesExigido; m++) {
                if (!mesesQuitados[m]) {
                    return false; // Achou um mês devido ou não gerado na base = DEVEDOR!
                }
            }

            return true; // Passou limpo por todos os meses
        }
        return false;
    }

    /**
     * Matriz no formato antigo (booleans), mantida para os clientes já instalados.
     * true = o mês não é dívida (PAGO, D.M ou desconto de 100%). Avulsos não aparecem.
     */
    public List<Object[]> obterMatrizContribuicoes(int ano, String busca) {
        List<Object[]> matriz = new ArrayList<>();
        Map<Integer, Map<Integer, Contribuicao>> porJogador = contribuicoesPorJogador(ano);

        for (Jogador j : jogadoresDaMatriz(busca)) {
            Object[] linha = new Object[14];
            linha[0] = j.getId();
            linha[1] = nomeExibir(j);

            Map<Integer, Contribuicao> meses = porJogador.getOrDefault(j.getId(), Collections.emptyMap());
            for (int mes = 1; mes <= 12; mes++) {
                Contribuicao c = meses.get(mes);
                linha[mes + 1] = c != null && !c.isDivida();
            }
            matriz.add(linha);
        }
        return matriz;
    }

    /** Matriz com a situação, o desconto e os valores de cada mês (telas novas). */
    public List<LinhaContribuicaoDTO> obterMatrizDetalhada(int ano, String busca) {
        List<LinhaContribuicaoDTO> matriz = new ArrayList<>();
        Map<Integer, Map<Integer, Contribuicao>> porJogador = contribuicoesPorJogador(ano);

        for (Jogador j : jogadoresDaMatriz(busca)) {
            Map<Integer, Contribuicao> meses = porJogador.getOrDefault(j.getId(), Collections.emptyMap());
            List<MesContribuicaoDTO> lista = new ArrayList<>(12);
            for (int mes = 1; mes <= 12; mes++) {
                Contribuicao c = meses.get(mes);
                lista.add(c != null ? MesContribuicaoDTO.de(c, regraCobranca.cobravel(ano, mes, j.getDataAdmissao())) : null);
            }
            String apelido = (j.getApelido() != null && !j.getApelido().trim().isEmpty()) ? j.getApelido().trim() : null;
            String nomeCompleto = j.getNome() != null ? j.getNome().trim() : nomeExibir(j);
            matriz.add(new LinhaContribuicaoDTO(j.getId(), nomeExibir(j), apelido, nomeCompleto, lista));
        }
        return matriz;
    }

    // --- D.M (RF28, RN20) ---

    /** Só em mês PENDENTE. O valor vira R$ 0,00; o desconto fica guardado. */
    @Transactional
    public MesContribuicaoDTO marcarDm(int jogadorId, int mes, int ano) {
        Contribuicao c = buscarObrigatoria(jogadorId, mes, ano);
        SituacaoContribuicao s = c.getSituacaoEfetiva();
        if (s == SituacaoContribuicao.DM) {
            throw new RegraNegocioException(MSG_JA_EM_DM);
        }
        if (s != SituacaoContribuicao.PENDENTE) {
            throw new RegraNegocioException(MSG_DM_SO_PENDENTE);
        }
        c.setSituacao(SituacaoContribuicao.DM);
        c.setValor(BigDecimal.ZERO.setScale(2));
        c.setDataPagamento(null);
        return salvarMes(c);
    }

    /** Volta o mês para PENDENTE; o desconto guardado volta a valer. */
    @Transactional
    public MesContribuicaoDTO removerDm(int jogadorId, int mes, int ano) {
        Contribuicao c = buscarObrigatoria(jogadorId, mes, ano);
        if (c.getSituacaoEfetiva() != SituacaoContribuicao.DM) {
            throw new RegraNegocioException(MSG_NAO_ESTA_EM_DM);
        }
        voltarParaPendente(c);
        return salvarMes(c);
    }

    // --- Desconto (RN21) ---

    /**
     * Aplica ou altera o desconto de um mês PENDENTE (0 <= desconto <= mensalidade).
     * Desconto de 100% quita o mês automaticamente (PAGO com R$ 0,00), mantendo o desconto
     * registrado para se distinguir do D.M. Desconto 0 equivale a remover.
     */
    @Transactional
    public MesContribuicaoDTO aplicarDesconto(int jogadorId, int mes, int ano, BigDecimal desconto) {
        if (desconto == null) {
            throw erroDesconto("Informe o valor do desconto.");
        }
        if (desconto.signum() < 0) {
            throw erroDesconto("O desconto não pode ser negativo.");
        }
        Contribuicao c = buscarObrigatoria(jogadorId, mes, ano);
        if (c.getSituacaoEfetiva() != SituacaoContribuicao.PENDENTE) {
            throw new RegraNegocioException(MSG_DESCONTO_SO_PENDENTE);
        }
        BigDecimal valorDesconto = desconto.setScale(2, RoundingMode.HALF_UP);
        if (valorDesconto.compareTo(c.getMensalidade()) > 0) {
            throw erroDesconto("O desconto não pode ser maior que a mensalidade ("
                    + formatarMoeda(c.getMensalidade()) + ").");
        }

        c.setDesconto(valorDesconto);
        if (c.getValorDevido().signum() == 0) {
            quitar(c); // Desc. 100%
        } else {
            c.setValor(c.getMensalidade());
        }
        return salvarMes(c);
    }

    /** Remove o desconto de um mês PENDENTE. */
    @Transactional
    public MesContribuicaoDTO removerDesconto(int jogadorId, int mes, int ano) {
        Contribuicao c = buscarObrigatoria(jogadorId, mes, ano);
        if (c.getSituacaoEfetiva() != SituacaoContribuicao.PENDENTE) {
            throw new RegraNegocioException(MSG_DESCONTO_SO_PENDENTE);
        }
        c.setDesconto(BigDecimal.ZERO.setScale(2));
        c.setValor(c.getMensalidade());
        return salvarMes(c);
    }

    public String obterTextoRecibo(int idJogador, int mes, int ano) {
        Optional<Jogador> jOpt = jogadorRepository.findById(idJogador);
        String nome = jOpt
                .map(j -> (j.getApelido() != null && !j.getApelido().trim().isEmpty()) ? j.getApelido() : j.getNome())
                .orElse("Jogador");

        String[] mesesNomes = { "", "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho", "Agosto",
                "Setembro", "Outubro", "Novembro", "Dezembro" };
        String nomeMes = (mes >= 1 && mes <= 12) ? mesesNomes[mes] : String.valueOf(mes);

        Optional<Contribuicao> cOpt = contribuicaoRepository.findByJogadorIdAndMesAndAno(idJogador, mes, ano);
        String detalhe = "✅ *Status:* PAGO\n\n";
        if (cOpt.isPresent()) {
            Contribuicao c = cOpt.get();
            if (c.getSituacaoEfetiva() == SituacaoContribuicao.DM) {
                detalhe = "📌 *Status:* D.M (dispensa de mensalidade, sem cobrança)\n\n";
            } else if (c.getSituacaoEfetiva() == SituacaoContribuicao.PAGO) {
                StringBuilder sb = new StringBuilder("✅ *Status:* PAGO\n");
                if (c.getDesconto() != null && c.getDesconto().signum() > 0) {
                    sb.append("🏷️ *Desconto:* ").append(formatarMoeda(c.getDesconto())).append("\n");
                }
                if (c.getValor() != null) {
                    sb.append("💵 *Valor pago:* ").append(formatarMoeda(c.getValor())).append("\n");
                }
                detalhe = sb.append("\n").toString();
            }
        }

        return "🧾 *RECIBO DE CONTRIBUIÇÃO - CANA*\n\n" +
                "👤 *Jogador:* " + nome + "\n" +
                "📅 *Referência:* " + nomeMes + "/" + ano + "\n" +
                detalhe +
                "Obrigado por manter sua contribuição em dia com a associação!";
    }

    /**
     * Estorno: o mês PAGO (ou em D.M) volta para PENDENTE, mantendo o desconto.
     * A linha não é mais apagada. Mês pendente ou sem registro: nada a fazer.
     */
    @Transactional
    public String excluirPagamento(int idJogador, int mes, int ano) {
        Optional<Contribuicao> opt = contribuicaoRepository.findByJogadorIdAndMesAndAno(idJogador, mes, ano);
        if (opt.isPresent() && opt.get().getSituacaoEfetiva() != SituacaoContribuicao.PENDENTE) {
            Contribuicao c = opt.get();
            voltarParaPendente(c);
            contribuicaoRepository.save(c);
        }
        return "OK";
    }

    // --- Apoio ---

    private static Contribuicao mesPendente(int jogadorId, int mes, int ano, BigDecimal mensalidade) {
        Contribuicao c = new Contribuicao();
        c.setJogadorId(jogadorId);
        c.setAno(ano);
        c.setMes(mes);
        c.setMensalidade(mensalidade);
        c.setDesconto(BigDecimal.ZERO);
        c.setValor(mensalidade);
        c.setSituacao(SituacaoContribuicao.PENDENTE);
        return c;
    }

    private void quitar(Contribuicao c) {
        c.setSituacao(SituacaoContribuicao.PAGO);
        c.setValor(c.getValorDevido());
        c.setDataPagamento(LocalDate.now(FUSO_BRASIL));
    }

    private void voltarParaPendente(Contribuicao c) {
        c.setSituacao(SituacaoContribuicao.PENDENTE);
        c.setValor(c.getMensalidade());
        c.setDataPagamento(null);
    }

    private MesContribuicaoDTO salvarMes(Contribuicao c) {
        LocalDate admissao = jogadorRepository.findById(c.getJogadorId()).map(Jogador::getDataAdmissao).orElse(null);
        return MesContribuicaoDTO.de(contribuicaoRepository.save(c), regraCobranca.cobravel(c.getAno(), c.getMes(), admissao));
    }

    private Contribuicao buscarObrigatoria(int jogadorId, int mes, int ano) {
        return contribuicaoRepository.findByJogadorIdAndMesAndAno(jogadorId, mes, ano)
                .orElseThrow(() -> new RecursoNaoEncontradoException(MSG_SEM_REGISTRO));
    }

    /** Ativos que participam das contribuições (sem avulsos), filtrados pela busca e em ordem de nome. */
    private List<Jogador> jogadoresDaMatriz(String busca) {
        List<Jogador> todos = jogadorRepository.findAll();
        if (todos == null) {
            return List.of();
        }
        String buscaLimpa = (busca != null) ? busca.trim().toLowerCase() : "";
        List<Jogador> lista = new ArrayList<>();
        for (Jogador j : todos) {
            // Inativo some da tela, mas as contribuições dele continuam no banco
            if (!j.getAtivo() || !RegraJogador.participaDasContribuicoes(j)) {
                continue;
            }
            // A busca encontra pelo apelido e pelo nome, seja qual for a coluna exibida na tela
            if (!buscaLimpa.isEmpty() && !contemBusca(j.getApelido(), buscaLimpa) && !contemBusca(j.getNome(), buscaLimpa)) {
                continue;
            }
            lista.add(j);
        }
        lista.sort((a, b) -> nomeExibir(a).compareToIgnoreCase(nomeExibir(b)));
        return lista;
    }

    private Map<Integer, Map<Integer, Contribuicao>> contribuicoesPorJogador(int ano) {
        Map<Integer, Map<Integer, Contribuicao>> mapa = new HashMap<>();
        for (Contribuicao c : contribuicaoRepository.findByAno(ano)) {
            mapa.computeIfAbsent(c.getJogadorId(), k -> new HashMap<>()).put(c.getMes(), c);
        }
        return mapa;
    }

    private static String nomeExibir(Jogador j) {
        return (j.getApelido() != null && !j.getApelido().trim().isEmpty())
                ? j.getApelido().trim()
                : (j.getNome() != null ? j.getNome().trim() : "Jogador " + j.getId());
    }

    private static boolean contemBusca(String texto, String buscaMinuscula) {
        return texto != null && texto.toLowerCase().contains(buscaMinuscula);
    }

    private static ValidacaoException erroDesconto(String mensagem) {
        return new ValidacaoException(Map.of("desconto", mensagem));
    }

    static String formatarMoeda(BigDecimal v) {
        NumberFormat nf = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
        return nf.format(v).replace(' ', ' ');
    }
}
