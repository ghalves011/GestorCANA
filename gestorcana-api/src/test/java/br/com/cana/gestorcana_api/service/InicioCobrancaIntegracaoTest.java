package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.InadimplenteDTO;
import br.com.cana.gestorcana_api.dto.LinhaContribuicaoDTO;
import br.com.cana.gestorcana_api.dto.MesContribuicaoDTO;
import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import br.com.cana.gestorcana_api.util.RegraJogador;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Início da cobrança = max(admissão, gestorcana.inicio-cobranca = 2026-01-01), no gestorcana_test.
 *
 * Um jogador antigo (admissão real em 2015) nunca tem dívida de antes de 2026, mesmo que existam
 * linhas PENDENTE de 2025 no banco (um lote antigo). A partir de 2026 nada muda em relação à
 * regra anterior (só a admissão).
 */
@SpringBootTest
@Transactional // Rollback automático
class InicioCobrancaIntegracaoTest {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final BigDecimal CINQUENTA = new BigDecimal("50.00");
    private static final LocalDate EM_2015 = LocalDate.of(2015, 3, 10);

    @Autowired
    private ContribuicaoRepository contribuicaoRepository;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private ContribuicaoService contribuicaoService;
    @Autowired
    private RegraCobranca regraCobranca;

    /** "Hoje" = 19/12/2026: todos os meses de 2025 e 2026 já venceram. */
    private InadimplenciaService inadimplencia() {
        return new InadimplenciaService(contribuicaoRepository, jogadorRepository, regraCobranca,
                Clock.fixed(Instant.parse("2026-12-19T15:00:00Z"), FUSO));
    }

    private Jogador jogador(String nome, LocalDate admissao) {
        Jogador j = new Jogador();
        j.setNome(nome);
        j.setPosicao("Meia");
        j.setAtivo(true);
        j.setDataAdmissao(admissao);
        return jogadorRepository.saveAndFlush(j);
    }

    /** Meses de mesDe a mesAte do ano, todos na mesma situação (como um lote antigo). */
    private void meses(Jogador j, int ano, int mesDe, int mesAte, SituacaoContribuicao situacao) {
        for (int mes = mesDe; mes <= mesAte; mes++) {
            Contribuicao c = new Contribuicao();
            c.setJogadorId(j.getId());
            c.setAno(ano);
            c.setMes(mes);
            c.setMensalidade(CINQUENTA);
            c.setDesconto(BigDecimal.ZERO);
            c.setValor(CINQUENTA);
            c.setSituacao(situacao);
            if (situacao == SituacaoContribuicao.PAGO) {
                c.setDataPagamento(LocalDate.of(ano, mes, 5));
            }
            contribuicaoRepository.save(c);
        }
        contribuicaoRepository.flush();
    }

    private List<Integer> mesesDevidos(Jogador j, int ano) {
        return inadimplencia().listarDividasVencidas(ano, 12).stream()
                .filter(d -> d.jogadorId().equals(j.getId()))
                .flatMap(d -> d.meses().stream().map(InadimplenteDTO.MesDevidoDTO::mes))
                .toList();
    }

    private long pendentesVencidas(int ano) {
        return contribuicaoRepository.contarPendentesVencidas(ano, 12,
                RegraJogador.idsIsentosMensalidade(jogadorRepository.findAll()), regraCobranca.inicioCobrancaEmMeses());
    }

    private long situacoesDoMes(int ano, int mes) {
        return contribuicaoRepository.contarSituacoesDoMes(ano, mes,
                        RegraJogador.idsIsentosMensalidade(jogadorRepository.findAll()), regraCobranca.inicioCobrancaEmMeses())
                .stream().mapToLong(l -> ((Number) l[1]).longValue()).sum();
    }

    private List<Boolean> dividaNaMatriz(Jogador j, int ano) {
        LinhaContribuicaoDTO linha = contribuicaoService.obterMatrizDetalhada(ano, j.getNome()).stream()
                .filter(l -> l.jogadorId().equals(j.getId())).findFirst().orElseThrow();
        return linha.meses().stream().map(m -> m != null && m.divida()).toList();
    }

    private static List<Integer> de(int a, int b) {
        return IntStream.rangeClosed(a, b).boxed().toList();
    }

    @Test
    @DisplayName("Jogador antigo (2015) ou sem admissão, com 2025 em aberto: nada de 2025 conta em lugar nenhum")
    void nadaAntesDoInicioConta() {
        long pendentesAntes = pendentesVencidas(2025);
        long situacoesAntes = situacoesDoMes(2025, 6);

        Jogador veterano = jogador("Veterano Inicio Cobranca", EM_2015);
        Jogador semData = jogador("Sem Data Inicio Cobranca", null);
        meses(veterano, 2025, 1, 12, SituacaoContribuicao.PENDENTE);
        meses(semData, 2025, 1, 12, SituacaoContribuicao.PENDENTE);

        // Inadimplentes (relatório e base da cobrança RF23)
        assertEquals(List.of(), mesesDevidos(veterano, 2025));
        assertEquals(List.of(), mesesDevidos(semData, 2025));
        assertTrue(inadimplencia().relatorio(2025, 12).inadimplentes().stream()
                .noneMatch(d -> d.jogadorId().equals(veterano.getId()) || d.jogadorId().equals(semData.getId())));
        // Pendências do resumo da virada e prestação de contas
        assertEquals(pendentesAntes, pendentesVencidas(2025));
        assertEquals(situacoesAntes, situacoesDoMes(2025, 6));
        // Matriz: nenhum mês de 2025 é dívida
        assertEquals(java.util.Collections.nCopies(12, false), dividaNaMatriz(veterano, 2025));
    }

    @Test
    @DisplayName("Pode jogar: o jogador antigo com 2025 em aberto e o ano atual pago pode jogar")
    void podeJogarIgnoraAntesDoInicio() {
        LocalDate hoje = LocalDate.now(FUSO);
        int anoAtual = hoje.getYear();

        Jogador veterano = jogador("Veterano Pode Jogar", EM_2015);
        meses(veterano, 2025, 1, 12, SituacaoContribuicao.PENDENTE);
        meses(veterano, anoAtual, 1, 12, SituacaoContribuicao.PAGO);
        assertTrue(contribuicaoService.podeJogar(veterano.getId()));

        // E continua cobrado desde janeiro do ano atual: janeiro em aberto barra (se já venceu)
        Jogador devendoJaneiro = jogador("Veterano Devendo Janeiro", EM_2015);
        meses(devendoJaneiro, anoAtual, 1, 1, SituacaoContribuicao.PENDENTE);
        meses(devendoJaneiro, anoAtual, 2, 12, SituacaoContribuicao.PAGO);
        boolean janeiroVencido = !(hoje.getMonthValue() == 1 && hoje.getDayOfMonth() <= 10);
        assertEquals(!janeiroVencido, contribuicaoService.podeJogar(devendoJaneiro.getId()));
    }

    @Test
    @DisplayName("Regressão 2026: admissões a partir de 2026 dão o mesmo resultado de antes; a de 2015 cobra de janeiro")
    void regressao2026() {
        Jogador fundador = jogador("Fundador Inicio Cobranca", LocalDate.of(2026, 1, 1));
        Jogador junho = jogador("Junho Inicio Cobranca", LocalDate.of(2026, 6, 15));
        Jogador veterano = jogador("Veterano 2026 Inicio Cobranca", EM_2015);
        // Lotes antigos de janeiro a dezembro para todos (como os gerados antes da regra da admissão)
        for (Jogador j : List.of(fundador, junho, veterano)) {
            meses(j, 2026, 1, 12, SituacaoContribuicao.PENDENTE);
        }

        assertEquals(de(1, 12), mesesDevidos(fundador, 2026));
        assertEquals(de(6, 12), mesesDevidos(junho, 2026));
        assertEquals(de(1, 12), mesesDevidos(veterano, 2026), "2015 cobra 2026 inteiro, igual a 01/01/2026");

        List<Boolean> matrizJunho = dividaNaMatriz(junho, 2026);
        assertEquals(java.util.Collections.nCopies(5, false), matrizJunho.subList(0, 5));
        assertEquals(java.util.Collections.nCopies(7, true), matrizJunho.subList(5, 12));
        assertEquals(java.util.Collections.nCopies(12, true), dividaNaMatriz(veterano, 2026));

        // A resposta de D.M/desconto também usa a regra: maio do "junho" não é dívida
        MesContribuicaoDTO maio = contribuicaoService.aplicarDesconto(junho.getId(), 5, 2026, new BigDecimal("10"));
        assertFalse(maio.divida());
        MesContribuicaoDTO julho = contribuicaoService.aplicarDesconto(junho.getId(), 7, 2026, new BigDecimal("10"));
        assertTrue(julho.divida());
    }
}
