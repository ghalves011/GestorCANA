package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.InadimplenteDTO;
import br.com.cana.gestorcana_api.dto.InadimplenteDTO.MesDevidoDTO;
import br.com.cana.gestorcana_api.dto.RelatorioInadimplentesDTO;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.util.FormatadorUtil;
import br.com.cana.gestorcana_api.util.MesUtil;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import br.com.cana.gestorcana_api.util.RegraJogador;
import br.com.cana.gestorcana_api.util.VencimentoUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Inadimplência: quem deve, quais meses e quanto.
 *
 * É dívida o mês PENDENTE com valor devido maior que zero e já vencido (RN18: vence no dia 10,
 * no fuso de São Paulo), a partir do início da cobrança do jogador (RegraCobranca). D.M e desconto de 100%
 * não são dívida. O jogador entra na lista se tiver pelo menos um desses meses; os meses mostrados
 * e o total são exatamente eles. Goleiros, avulsos (RegraJogador) e jogadores inativos ficam
 * de fora, com o mesmo critério das pendências da virada.
 *
 * listarDividasVencidas é a consulta reaproveitável: o relatório usa agora e a cobrança pelo
 * WhatsApp (RF23) vai usar depois, com o detalhamento mês a mês.
 */
@Service
@Transactional(readOnly = true)
public class InadimplenciaService {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    static final String MSG_MES_INVALIDO = "Mês inválido. Informe um mês de 1 a 12.";
    static final String MSG_ANO_INVALIDO = "Ano inválido. Informe um ano entre " + CaixaService.ANO_MINIMO
            + " e " + CaixaService.ANO_MAXIMO + ".";

    private final ContribuicaoRepository contribuicaoRepository;
    private final JogadorRepository jogadorRepository;
    private final RegraCobranca regraCobranca;
    private final Clock relogio;

    @Autowired
    public InadimplenciaService(ContribuicaoRepository contribuicaoRepository, JogadorRepository jogadorRepository,
                                RegraCobranca regraCobranca) {
        this(contribuicaoRepository, jogadorRepository, regraCobranca, Clock.system(FUSO_BRASIL));
    }

    // Usado nos testes para fixar o "hoje".
    InadimplenciaService(ContribuicaoRepository contribuicaoRepository, JogadorRepository jogadorRepository,
                         RegraCobranca regraCobranca, Clock relogio) {
        this.contribuicaoRepository = contribuicaoRepository;
        this.jogadorRepository = jogadorRepository;
        this.regraCobranca = regraCobranca;
        this.relogio = relogio;
    }

    /** Hoje no Brasil, qualquer que seja o fuso do servidor. */
    LocalDate hoje() {
        return LocalDate.ofInstant(relogio.instant(), FUSO_BRASIL);
    }

    /** Último mês já vencido (o padrão do filtro "até o mês"). */
    public YearMonth ultimoMesVencido() {
        return VencimentoUtil.ultimoMesVencido(hoje());
    }

    /**
     * Os inadimplentes do ano, de janeiro até ateMes, com a dívida mês a mês.
     * Meses ainda não vencidos nunca entram: ateMes é limitado ao último mês vencido do ano.
     * Do maior para o menor total devido; no empate, pelo apelido.
     */
    public List<InadimplenteDTO> listarDividasVencidas(int ano, int ateMes) {
        int limite = Math.min(ateMes, VencimentoUtil.ultimoMesVencido(ano, hoje()));
        if (limite < 1) {
            return List.of();
        }
        List<Integer> idsIsentos = RegraJogador.idsIsentosMensalidade(jogadorRepository.findAll());
        return agrupar(ano, contribuicaoRepository.listarDividasVencidas(ano, limite, idsIsentos,
                regraCobranca.inicioCobrancaEmMeses()));
    }

    /**
     * O relatório de inadimplentes. Sem filtros: até o último mês já vencido.
     * Só o ano: até o último mês vencido daquele ano. Um mês ainda não vencido é recusado (400).
     */
    public RelatorioInadimplentesDTO relatorio(Integer ano, Integer ateMes) {
        LocalDate hoje = hoje();
        if (ano == null) {
            YearMonth padrao = VencimentoUtil.ultimoMesVencido(hoje);
            ano = padrao.getYear();
            if (ateMes == null) {
                ateMes = padrao.getMonthValue();
            }
        }
        if (ano < CaixaService.ANO_MINIMO || ano > CaixaService.ANO_MAXIMO) {
            throw new ValidacaoException(Map.of("ano", MSG_ANO_INVALIDO));
        }

        int ultimoVencido = VencimentoUtil.ultimoMesVencido(ano, hoje);
        if (ultimoVencido < 1) {
            throw new ValidacaoException(Map.of("ano", "Nenhuma mensalidade de " + ano + " venceu ainda."));
        }
        if (ateMes == null) {
            ateMes = ultimoVencido;
        }
        if (ateMes < 1 || ateMes > 12) {
            throw new ValidacaoException(Map.of("ateMes", MSG_MES_INVALIDO));
        }
        if (ateMes > ultimoVencido) {
            throw new ValidacaoException(Map.of("ateMes", "A mensalidade de " + MesUtil.referencia(ateMes, ano)
                    + " ainda não venceu (vence no dia " + VencimentoUtil.DIA_VENCIMENTO + "). Escolha até "
                    + MesUtil.referencia(ultimoVencido, ano) + "."));
        }

        List<Integer> idsIsentos = RegraJogador.idsIsentosMensalidade(jogadorRepository.findAll());
        List<Object[]> linhas = contribuicaoRepository.listarDividasVencidas(ano, ateMes, idsIsentos,
                regraCobranca.inicioCobrancaEmMeses());
        List<InadimplenteDTO> inadimplentes = agrupar(ano, linhas);
        // A soma geral veio do banco, repetida em toda linha (SUM() OVER ())
        BigDecimal totalGeral = linhas.isEmpty() ? ZERO : dinheiro(linhas.get(0)[9]);

        return new RelatorioInadimplentesDTO(ano, ateMes, MesUtil.referencia(ateMes, ano),
                inadimplentes, inadimplentes.size(), totalGeral);
    }

    /** Nome do arquivo: "Inadimplentes_ate_2026-11.xlsx". */
    public static String nomeArquivo(RelatorioInadimplentesDTO r) {
        return String.format("Inadimplentes_ate_%04d-%02d.xlsx", r.ano(), r.ateMes());
    }

    /**
     * Junta as linhas (uma por mês) em uma por jogador. A consulta já vem na ordem final
     * e com o total de cada jogador somado no banco: aqui só se agrupa, sem somar.
     */
    private static List<InadimplenteDTO> agrupar(int ano, List<Object[]> linhas) {
        List<InadimplenteDTO> resultado = new ArrayList<>();
        Integer jogadorAtual = null;
        String apelido = null;
        String nome = null;
        String telefone = null;
        BigDecimal totalJogador = null;
        List<MesDevidoDTO> meses = new ArrayList<>();

        for (Object[] l : linhas) {
            Integer jogadorId = ((Number) l[0]).intValue();
            if (!Objects.equals(jogadorId, jogadorAtual)) {
                if (jogadorAtual != null) {
                    resultado.add(inadimplente(jogadorAtual, apelido, nome, telefone, meses, totalJogador));
                }
                jogadorAtual = jogadorId;
                apelido = (String) l[1];
                nome = (String) l[2];
                telefone = formatarTelefone((String) l[3]);
                totalJogador = dinheiro(l[8]);
                meses = new ArrayList<>();
            }
            int mes = ((Number) l[4]).intValue();
            meses.add(new MesDevidoDTO(ano, mes, MesUtil.abreviado(mes), dinheiro(l[5]), dinheiro(l[6]),
                    dinheiro(l[7])));
        }
        if (jogadorAtual != null) {
            resultado.add(inadimplente(jogadorAtual, apelido, nome, telefone, meses, totalJogador));
        }
        return resultado;
    }

    private static InadimplenteDTO inadimplente(Integer jogadorId, String apelido, String nome, String telefone,
                                                List<MesDevidoDTO> meses, BigDecimal total) {
        String abreviados = meses.stream().map(MesDevidoDTO::mesAbreviado).collect(Collectors.joining(", "));
        return new InadimplenteDTO(jogadorId, apelido, nome, telefone, List.copyOf(meses), abreviados, meses.size(),
                total);
    }

    /**
     * Telefone principal no formato "(19) 99999-9999" (FormatadorUtil.mascaraTelefone).
     * Vazio vira null (célula em branco); o 55 do país na frente é tirado antes de formatar.
     * Um número fora do padrão (nem 10 nem 11 dígitos) sai como foi cadastrado.
     */
    static String formatarTelefone(String telefone) {
        if (telefone == null || telefone.isBlank()) {
            return null;
        }
        String digitos = telefone.replaceAll("\\D", "");
        if (digitos.startsWith("55") && (digitos.length() == 12 || digitos.length() == 13)) {
            return FormatadorUtil.mascaraTelefone(digitos.substring(2));
        }
        return FormatadorUtil.mascaraTelefone(telefone.trim());
    }

    private static BigDecimal dinheiro(Object valor) {
        if (valor == null) {
            return ZERO;
        }
        BigDecimal b = valor instanceof BigDecimal bd ? bd : new BigDecimal(valor.toString());
        return b.setScale(2, RoundingMode.HALF_EVEN);
    }
}
