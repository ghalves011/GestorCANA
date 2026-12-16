package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.PreviaReajusteDTO;
import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.exception.DescontosAConfirmarException;
import br.com.cana.gestorcana_api.exception.RegraNegocioException;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.repository.TemporadaRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Valor da mensalidade com vigência (V7) e reajuste, no gestorcana_test. Cada teste faz rollback.
 * ANO (2099) não tem dados reais; a carga inicial da V7 (R$ 50,00 desde jan/2026) vale para ele.
 */
@SpringBootTest
@Transactional
class MensalidadeServiceTest {

    private static final int ANO = 2099;

    @Autowired
    private MensalidadeService mensalidadeService;
    @Autowired
    private ContribuicaoService contribuicaoService;
    @Autowired
    private ContribuicaoRepository contribuicaoRepository;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private TemporadaRepository temporadaRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager em;

    @BeforeEach
    void anoSemDados() {
        assumeTrue(contribuicaoRepository.findByAno(ANO).isEmpty(), "o gestorcana_test não deveria ter contribuições de " + ANO);
        assumeTrue(!temporadaRepository.existsByAno(ANO), "o gestorcana_test não deveria ter a temporada " + ANO);
    }

    // --- Apoio ---

    private Jogador jogador(String nome) {
        Jogador j = new Jogador();
        j.setNome(nome);
        j.setPosicao("Meia");
        j.setAtivo(true);
        return jogadorRepository.saveAndFlush(j);
    }

    /** Jogador com os 12 meses de ANO PENDENTE de R$ 50,00 (como o lote de hoje). */
    private Jogador jogadorComLote(String nome) {
        Jogador j = jogador(nome);
        for (int mes = 1; mes <= 12; mes++) {
            Contribuicao c = new Contribuicao();
            c.setJogadorId(j.getId());
            c.setAno(ANO);
            c.setMes(mes);
            c.setMensalidade(new BigDecimal("50.00"));
            c.setValor(new BigDecimal("50.00"));
            c.setSituacao(SituacaoContribuicao.PENDENTE);
            contribuicaoRepository.save(c);
        }
        contribuicaoRepository.flush();
        return j;
    }

    private Contribuicao mes(Jogador j, int mes) {
        em.flush();
        em.clear();
        return contribuicaoRepository.findByJogadorIdAndMesAndAno(j.getId(), mes, ANO).orElseThrow();
    }

    private void vigencia(int ano, int mesInicio, String valor) {
        jdbc.update("insert into valor_mensalidade (ano, mes_inicio, valor) values (?, ?, ?)",
                ano, mesInicio, new BigDecimal(valor));
    }

    private int vigencias() {
        return jdbc.queryForObject("select count(*) from valor_mensalidade", Integer.class);
    }

    /** Tudo o que importa das contribuições de ANO, para comparar antes e depois. */
    private List<Map<String, Object>> fotoDoAno() {
        em.flush();
        return jdbc.queryForList("select id, situacao, pago, mensalidade, desconto, valor, datapagamento "
                + "from contribuicao where ano = ? order by id", ANO);
    }

    private static void assertDinheiro(String esperado, BigDecimal atual) {
        assertEquals(0, new BigDecimal(esperado).compareTo(atual), "esperado " + esperado + ", veio " + atual);
    }

    // --- valorVigente ---

    @Test
    @DisplayName("valorVigente: jan/2026 = R$ 50,00 (carga inicial); vigência no meio do ano; passa para o ano seguinte")
    void valorVigente() {
        assertDinheiro("50", mensalidadeService.valorVigente(2026, 1));
        assertDinheiro("50", mensalidadeService.valorVigente(2026, 12));

        vigencia(2026, 7, "60.00");
        assertDinheiro("50", mensalidadeService.valorVigente(2026, 6));
        assertDinheiro("60", mensalidadeService.valorVigente(2026, 7));
        assertDinheiro("60", mensalidadeService.valorVigente(2026, 12));
        // O reajuste de julho/2026 vale em janeiro/2027 enquanto não houver outro registro
        assertDinheiro("60", mensalidadeService.valorVigente(2027, 1));

        vigencia(2027, 3, "70.00");
        assertDinheiro("60", mensalidadeService.valorVigente(2027, 2));
        assertDinheiro("70", mensalidadeService.valorVigente(2027, 3));
        assertDinheiro("70", mensalidadeService.valorVigente(ANO, 1));
    }

    @Test
    @DisplayName("valorVigente: sem registro anterior é erro claro (nunca um valor padrão); mês inválido é 400")
    void valorVigenteSemRegistro() {
        RegraNegocioException e = assertThrows(RegraNegocioException.class,
                () -> mensalidadeService.valorVigente(2025, 12));
        assertEquals("Não há valor de mensalidade cadastrado para Dezembro/2025. "
                + "O primeiro valor cadastrado vale a partir de Janeiro/2026.", e.getMessage());

        assertThrows(ValidacaoException.class, () -> mensalidadeService.valorVigente(2026, 0));
        assertThrows(ValidacaoException.class, () -> mensalidadeService.valorVigente(2026, 13));
    }

    // --- Lotes ---

    @Test
    @DisplayName("Gerar lote com dois valores no mesmo ano: R$ 50,00 até junho e R$ 60,00 a partir de julho")
    void loteComDoisValores() {
        vigencia(ANO, 7, "60.00");
        Jogador j = jogador("Lote Dois Valores");

        contribuicaoService.gerarLoteAnual(ANO);

        for (int m = 1; m <= 12; m++) {
            Contribuicao c = mes(j, m);
            String esperado = m >= 7 ? "60" : "50";
            assertDinheiro(esperado, c.getMensalidade());
            assertDinheiro(esperado, c.getValor());
            assertEquals(SituacaoContribuicao.PENDENTE, c.getSituacao());
        }
    }

    @Test
    @DisplayName("Regressão: com a carga inicial (R$ 50,00 desde jan/2026), o lote sai igual ao de hoje")
    void regressaoLoteIgualAoDeHoje() {
        Jogador antigo = jogador("Regressao Antigo");
        Jogador abril = jogador("Regressao Abril");
        abril.setDataAdmissao(LocalDate.of(ANO, 4, 10));
        jogadorRepository.saveAndFlush(abril);

        assertEquals("OK", contribuicaoService.gerarLoteAnual(ANO));
        em.flush();

        // O lote de hoje (antes da V7): PENDENTE, mensalidade = valor = R$ 50,00, sem desconto, pago = 0
        List<Map<String, Object>> linhas = jdbc.queryForList("select jogador_id, mes, situacao, pago, mensalidade, "
                + "desconto, valor, datapagamento from contribuicao where ano = ?", ANO);
        assertFalse(linhas.isEmpty());
        for (Map<String, Object> l : linhas) {
            assertEquals("PENDENTE", l.get("situacao"));
            assertEquals(0, ((Number) l.get("pago")).intValue());
            assertDinheiro("50.00", (BigDecimal) l.get("mensalidade"));
            assertDinheiro("50.00", (BigDecimal) l.get("valor"));
            assertDinheiro("0", (BigDecimal) l.get("desconto"));
            assertNull(l.get("datapagamento"));
        }
        assertEquals(12, linhas.stream().filter(l -> antigo.getId().equals(l.get("jogador_id"))).count());
        assertEquals(9, linhas.stream().filter(l -> abril.getId().equals(l.get("jogador_id"))).count());
    }

    // --- Reajuste ---

    @Test
    @DisplayName("Reajuste: PENDENTE muda a partir do mês; PAGO, D.M e meses anteriores ficam intactos; 100% continua 100%")
    void reajusteSoPendente() {
        Jogador j = jogadorComLote("Reajuste Pendente");
        contribuicaoService.aplicarDesconto(j.getId(), 3, ANO, new BigDecimal("50")); // Desc. 100% (quita)
        contribuicaoService.aplicarDesconto(j.getId(), 8, ANO, new BigDecimal("20")); // continua PENDENTE
        contribuicaoService.aplicarDesconto(j.getId(), 9, ANO, new BigDecimal("50")); // Desc. 100% depois do início
        contribuicaoService.registrarPagamento(j.getId(), 10, ANO);
        contribuicaoService.marcarDm(j.getId(), 11, ANO);
        Contribuicao pagoAntes = mes(j, 10);

        PreviaReajusteDTO r = mensalidadeService.reajustar(ANO, 7, new BigDecimal("60"), false);

        assertEquals(3, r.mesesAlterados()); // julho, agosto e dezembro (setembro e outubro PAGO, novembro D.M)
        assertEquals(1, r.jogadores());
        assertEquals(List.of(), r.quitadosPorDesconto());

        // Antes de julho: nada muda
        for (int m = 1; m <= 6; m++) {
            assertDinheiro("50", mes(j, m).getMensalidade());
        }
        // PENDENTE a partir de julho: mensalidade e valor novos; o desconto é mantido
        for (int m : new int[] {7, 12}) {
            Contribuicao c = mes(j, m);
            assertEquals(SituacaoContribuicao.PENDENTE, c.getSituacao());
            assertDinheiro("60", c.getMensalidade());
            assertDinheiro("60", c.getValor());
        }
        Contribuicao comDesconto = mes(j, 8);
        assertDinheiro("60", comDesconto.getMensalidade());
        assertDinheiro("20", comDesconto.getDesconto());
        assertDinheiro("40", comDesconto.getValorDevido());

        // Desconto de 100% (PAGO) continua 100%, com a mensalidade antiga
        for (int m : new int[] {3, 9}) {
            Contribuicao c = mes(j, m);
            assertEquals(SituacaoContribuicao.PAGO, c.getSituacao());
            assertTrue(c.isDescontoIntegral(), "mês " + m);
            assertDinheiro("50", c.getMensalidade());
            assertDinheiro("0", c.getValor());
        }
        // PAGO e D.M intactos
        Contribuicao pago = mes(j, 10);
        assertEquals(SituacaoContribuicao.PAGO, pago.getSituacao());
        assertDinheiro("50", pago.getMensalidade());
        assertDinheiro("50", pago.getValor());
        assertEquals(pagoAntes.getDataPagamento(), pago.getDataPagamento());
        Contribuicao dm = mes(j, 11);
        assertEquals(SituacaoContribuicao.DM, dm.getSituacao());
        assertDinheiro("50", dm.getMensalidade());
        assertDinheiro("0", dm.getValor());

        // A vigência foi gravada e passa a valer
        assertDinheiro("60", mensalidadeService.valorVigente(ANO, 7));
        assertDinheiro("50", mensalidadeService.valorVigente(ANO, 6));
    }

    @Test
    @DisplayName("Reajuste: desconto maior que o novo valor → 409 sem confirmar (nada gravado); com confirmação, limitado e quitado")
    void reajusteComDescontoMaior() {
        Jogador j = jogadorComLote("Reajuste Desconto");
        j.setApelido("Descontão");
        jogadorRepository.saveAndFlush(j);
        contribuicaoService.aplicarDesconto(j.getId(), 8, ANO, new BigDecimal("40"));
        contribuicaoService.aplicarDesconto(j.getId(), 9, ANO, new BigDecimal("10"));
        int vigenciasAntes = vigencias();
        List<Map<String, Object>> antes = fotoDoAno();

        DescontosAConfirmarException e = assertThrows(DescontosAConfirmarException.class,
                () -> mensalidadeService.reajustar(ANO, 7, new BigDecimal("30"), false));
        assertEquals("1 mês ficará quitado por desconto. Confirme os descontos para aplicar o reajuste.", e.getMessage());
        assertEquals(1, e.getQuitadosPorDesconto().size());
        PreviaReajusteDTO.QuitadoPorDesconto q = e.getQuitadosPorDesconto().get(0);
        assertEquals("Descontão", q.jogador());
        assertEquals(8, q.mes());
        assertEquals("Agosto/2099", q.referencia());
        assertDinheiro("50", q.mensalidadeAtual());
        assertDinheiro("40", q.desconto());
        assertDinheiro("30", q.descontoNovo());
        // Nada foi gravado
        assertEquals(antes, fotoDoAno());
        assertEquals(vigenciasAntes, vigencias());

        PreviaReajusteDTO r = mensalidadeService.reajustar(ANO, 7, new BigDecimal("30"), true);
        assertEquals(1, r.quitadosPorDesconto().size());

        Contribuicao quitado = mes(j, 8);
        assertEquals(SituacaoContribuicao.PAGO, quitado.getSituacao());
        assertTrue(quitado.isDescontoIntegral());
        assertDinheiro("30", quitado.getMensalidade());
        assertDinheiro("30", quitado.getDesconto());
        assertDinheiro("0", quitado.getValor());
        assertEquals(LocalDate.now(ZoneId.of("America/Sao_Paulo")), quitado.getDataPagamento());
        assertEquals(1, jdbc.queryForObject("select pago from contribuicao where id = ?", Integer.class, quitado.getId()));

        Contribuicao menor = mes(j, 9);
        assertEquals(SituacaoContribuicao.PENDENTE, menor.getSituacao());
        assertDinheiro("30", menor.getMensalidade());
        assertDinheiro("10", menor.getDesconto());
        assertDinheiro("20", menor.getValorDevido());
        assertEquals(vigenciasAntes + 1, vigencias());
    }

    @Test
    @DisplayName("Reajuste: temporada ENCERRADA bloqueia a prévia e o reajuste (RN02), sem gravar nada")
    void reajusteTemporadaEncerrada() {
        jogadorComLote("Reajuste Encerrada");
        jdbc.update("insert into temporada (id, ano, status) values (?, ?, 'ENCERRADA')", ANO, ANO);
        int vigenciasAntes = vigencias();
        List<Map<String, Object>> antes = fotoDoAno();

        RegraNegocioException e = assertThrows(RegraNegocioException.class,
                () -> mensalidadeService.reajustar(ANO, 7, new BigDecimal("60"), true));
        assertEquals("A temporada 2099 está encerrada e é somente leitura.", e.getMessage());
        assertThrows(RegraNegocioException.class, () -> mensalidadeService.previa(ANO, 7, new BigDecimal("60")));

        assertEquals(antes, fotoDoAno());
        assertEquals(vigenciasAntes, vigencias());
    }

    @Test
    @DisplayName("Reajuste de ano sem temporada cadastrada (2027): grava só a vigência")
    void reajusteAnoSemTemporada() {
        assumeTrue(!temporadaRepository.existsByAno(2027), "o gestorcana_test não deveria ter a temporada 2027");
        assumeTrue(contribuicaoRepository.findByAno(2027).isEmpty(), "nem contribuições de 2027");

        PreviaReajusteDTO r = mensalidadeService.reajustar(2027, 1, new BigDecimal("55"), false);

        assertEquals(0, r.mesesAlterados());
        assertEquals("Nenhum mês pendente muda de valor. Só a vigência de R$ 55,00 a partir de janeiro/2027 será gravada.",
                r.resumo());
        assertDinheiro("55", mensalidadeService.valorVigente(2027, 1));
        assertDinheiro("50", mensalidadeService.valorVigente(2026, 12));
        assertTrue(contribuicaoRepository.findByAno(2027).isEmpty());
    }

    @Test
    @DisplayName("Prévia: mostra exatamente o que o reajuste grava e não grava nada")
    void previaNaoGrava() {
        Jogador a = jogadorComLote("Previa A");
        Jogador b = jogadorComLote("Previa B");
        b.setAtivo(false); // inativo também entra
        jogadorRepository.saveAndFlush(b);
        contribuicaoService.registrarPagamento(a.getId(), 7, ANO);
        int vigenciasAntes = vigencias();
        List<Map<String, Object>> antes = fotoDoAno();

        PreviaReajusteDTO p = mensalidadeService.previa(ANO, 7, new BigDecimal("60.00"));

        assertEquals(antes, fotoDoAno());
        assertEquals(vigenciasAntes, vigencias());
        assertEquals(11, p.mesesAlterados());
        assertEquals(2, p.jogadores());
        assertEquals(12, p.mesFim());
        assertFalse(p.vigenciaExistente());
        assertEquals(1, p.valoresAnteriores().size());
        assertDinheiro("50", p.valoresAnteriores().get(0).valor());
        assertEquals("11 meses pendentes de 2 jogadores passarão de R$ 50,00 para R$ 60,00 a partir de julho/2099.",
                p.resumo());

        // O reajuste grava exatamente o que a prévia disse
        PreviaReajusteDTO r = mensalidadeService.reajustar(ANO, 7, new BigDecimal("60"), false);
        assertEquals(p, r);
        em.flush();
        assertEquals(11, jdbc.queryForObject("select count(*) from contribuicao where ano = ? and mensalidade = 60",
                Integer.class, ANO));
    }

    @Test
    @DisplayName("Reajuste: vigência já existente é atualizada; vigência seguinte no mesmo ano limita o período")
    void reajusteAtualizaVigenciaERespeitaSeguinte() {
        Jogador j = jogadorComLote("Reajuste Seguinte");
        vigencia(ANO, 10, "70.00");
        int vigenciasAntes = vigencias();

        PreviaReajusteDTO r = mensalidadeService.reajustar(ANO, 7, new BigDecimal("60"), false);
        assertEquals(9, r.mesFim());
        assertEquals(3, r.mesesAlterados());
        assertTrue(r.resumo().contains("(até setembro/2099; depois vale a vigência seguinte já cadastrada)"), r.resumo());
        for (int m = 10; m <= 12; m++) {
            assertDinheiro("50", mes(j, m).getMensalidade()); // fora do período: não muda
        }

        // Mesmo (ano, mês de início) de novo: troca o valor, não cria outra linha
        PreviaReajusteDTO r2 = mensalidadeService.reajustar(ANO, 7, new BigDecimal("62.5"), false);
        assertTrue(r2.vigenciaExistente());
        assertEquals(vigenciasAntes + 1, vigencias());
        assertDinheiro("62.50", mensalidadeService.valorVigente(ANO, 8));
        assertDinheiro("62.50", mes(j, 9).getMensalidade());
        assertDinheiro("70", mensalidadeService.valorVigente(ANO, 10));
    }

    @Test
    @DisplayName("Reajuste: valor <= 0, sem valor, mês fora de 1 a 12 ou ano inválido → 400 (ValidacaoException)")
    void reajusteValidacao() {
        assertThrows(ValidacaoException.class, () -> mensalidadeService.reajustar(ANO, 7, BigDecimal.ZERO, false));
        assertThrows(ValidacaoException.class, () -> mensalidadeService.reajustar(ANO, 7, new BigDecimal("-5"), false));
        assertThrows(ValidacaoException.class, () -> mensalidadeService.reajustar(ANO, 7, new BigDecimal("0.001"), false));
        assertThrows(ValidacaoException.class, () -> mensalidadeService.reajustar(ANO, 7, null, false));
        assertThrows(ValidacaoException.class, () -> mensalidadeService.reajustar(ANO, 0, new BigDecimal("60"), false));
        assertThrows(ValidacaoException.class, () -> mensalidadeService.reajustar(ANO, 13, new BigDecimal("60"), false));
        assertThrows(ValidacaoException.class, () -> mensalidadeService.reajustar(null, 7, new BigDecimal("60"), false));
        assertThrows(ValidacaoException.class, () -> mensalidadeService.previa(ANO, 13, new BigDecimal("60")));
    }
}
