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
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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
 * Regras de D.M (RF28, RN19, RN20), desconto (RN21) e avulso (RN23), no gestorcana_test.
 * Cada teste faz rollback.
 */
@SpringBootTest
@Transactional
class ContribuicaoServiceTest {

    // Ano sem dados reais
    private static final int ANO = 2099;
    private static final BigDecimal CINQUENTA = new BigDecimal("50.00");

    @Autowired
    private ContribuicaoService service;
    @Autowired
    private ContribuicaoRepository contribuicaoRepository;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager em;

    private Jogador jogador(String nome, String posicao) {
        Jogador j = new Jogador();
        j.setNome(nome);
        j.setPosicao(posicao);
        j.setAtivo(true);
        return jogadorRepository.saveAndFlush(j);
    }

    /** Jogador comum com o lote de ANO gerado (12 meses PENDENTE de R$ 50,00). */
    private Jogador jogadorComLote() {
        Jogador j = jogador("Teste Contribuição", "Meia");
        for (int mes = 1; mes <= 12; mes++) {
            Contribuicao c = new Contribuicao();
            c.setJogadorId(j.getId());
            c.setAno(ANO);
            c.setMes(mes);
            c.setMensalidade(CINQUENTA);
            c.setValor(CINQUENTA);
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

    /** Lê a coluna legada "pago" direto do banco. */
    private int pagoNoBanco(Jogador j, int mes) {
        em.flush();
        return jdbc.queryForObject("select pago from contribuicao where jogador_id = ? and mes = ? and ano = ?",
                Integer.class, j.getId(), mes, ANO);
    }

    private static void assertDinheiro(String esperado, BigDecimal atual) {
        assertEquals(0, new BigDecimal(esperado).compareTo(atual), "esperado " + esperado + ", veio " + atual);
    }

    // --- D.M ---

    @Test
    @DisplayName("D.M: marca em mês PENDENTE, valor vira R$ 0,00 e pago = 1")
    void marcarDm() {
        Jogador j = jogadorComLote();
        MesContribuicaoDTO dto = service.marcarDm(j.getId(), 3, ANO);

        assertEquals(SituacaoContribuicao.DM, dto.situacao());
        assertFalse(dto.divida());
        Contribuicao c = mes(j, 3);
        assertEquals(SituacaoContribuicao.DM, c.getSituacao());
        assertDinheiro("0", c.getValor());
        assertNull(c.getDataPagamento());
        assertEquals(1, pagoNoBanco(j, 3));
    }

    @Test
    @DisplayName("D.M: em mês PAGO responde 409 pedindo o estorno; em D.M, 409")
    void dmSoEmPendente() {
        Jogador j = jogadorComLote();
        service.registrarPagamento(j.getId(), 1, ANO);
        RegraNegocioException e = assertThrows(RegraNegocioException.class, () -> service.marcarDm(j.getId(), 1, ANO));
        assertTrue(e.getMessage().contains("Estorne o pagamento antes"));

        service.marcarDm(j.getId(), 2, ANO);
        assertThrows(RegraNegocioException.class, () -> service.marcarDm(j.getId(), 2, ANO));
    }

    @Test
    @DisplayName("D.M: remover volta para PENDENTE com a mensalidade e pago = 0")
    void removerDm() {
        Jogador j = jogadorComLote();
        service.marcarDm(j.getId(), 4, ANO);
        service.removerDm(j.getId(), 4, ANO);

        Contribuicao c = mes(j, 4);
        assertEquals(SituacaoContribuicao.PENDENTE, c.getSituacao());
        assertDinheiro("50", c.getValor());
        assertEquals(0, pagoNoBanco(j, 4));

        assertThrows(RegraNegocioException.class, () -> service.removerDm(j.getId(), 4, ANO));
    }

    @Test
    @DisplayName("D.M: o desconto fica guardado e volta a valer ao remover o D.M")
    void dmGuardaDesconto() {
        Jogador j = jogadorComLote();
        service.aplicarDesconto(j.getId(), 5, ANO, new BigDecimal("20"));
        service.marcarDm(j.getId(), 5, ANO);
        assertDinheiro("20", mes(j, 5).getDesconto());
        assertDinheiro("0", mes(j, 5).getValor());

        MesContribuicaoDTO dto = service.removerDm(j.getId(), 5, ANO);
        assertDinheiro("20", dto.desconto());
        assertDinheiro("30", dto.valorDevido());
    }

    @Test
    @DisplayName("D.M: mês em D.M não recebe pagamento (409)")
    void pagamentoEmDm() {
        Jogador j = jogadorComLote();
        service.marcarDm(j.getId(), 6, ANO);
        assertThrows(RegraNegocioException.class, () -> service.registrarPagamento(j.getId(), 6, ANO));
    }

    @Test
    @DisplayName("D.M e desconto em mês sem cobrança: 404 pedindo para gerar o lote")
    void semRegistro() {
        Jogador j = jogador("Sem Lote", "Meia");
        RecursoNaoEncontradoException e = assertThrows(RecursoNaoEncontradoException.class,
                () -> service.marcarDm(j.getId(), 1, ANO));
        assertTrue(e.getMessage().contains("Gere o lote"));
        assertThrows(RecursoNaoEncontradoException.class,
                () -> service.aplicarDesconto(j.getId(), 1, ANO, BigDecimal.TEN));
    }

    // --- Desconto ---

    @Test
    @DisplayName("Desconto: validação 0 <= desconto <= mensalidade (400)")
    void validacaoDesconto() {
        Jogador j = jogadorComLote();
        ValidacaoException neg = assertThrows(ValidacaoException.class,
                () -> service.aplicarDesconto(j.getId(), 1, ANO, new BigDecimal("-0.01")));
        assertTrue(neg.getMessage().contains("negativo"));

        ValidacaoException maior = assertThrows(ValidacaoException.class,
                () -> service.aplicarDesconto(j.getId(), 1, ANO, new BigDecimal("50.01")));
        assertTrue(maior.getMessage().contains("maior que a mensalidade"));
        assertTrue(maior.getMessage().contains("R$ 50,00"), maior.getMessage());

        assertThrows(ValidacaoException.class, () -> service.aplicarDesconto(j.getId(), 1, ANO, null));
        assertDinheiro("0", mes(j, 1).getDesconto());
    }

    @Test
    @DisplayName("Desconto parcial: pagamento grava o valor devido, mesmo que o cliente mande outro valor")
    void descontoParcialEPagamento() {
        Jogador j = jogadorComLote();
        MesContribuicaoDTO dto = service.aplicarDesconto(j.getId(), 2, ANO, new BigDecimal("20"));
        assertEquals(SituacaoContribuicao.PENDENTE, dto.situacao());
        assertDinheiro("30", dto.valorDevido());
        assertTrue(dto.divida());

        assertEquals("OK", service.registrarPagamento(j.getId(), 2, ANO));
        Contribuicao c = mes(j, 2);
        assertEquals(SituacaoContribuicao.PAGO, c.getSituacao());
        assertDinheiro("30", c.getValor());
        assertDinheiro("20", c.getDesconto());
        assertDinheiro("50", c.getMensalidade());
        assertEquals(LocalDate.now(ZoneId.of("America/Sao_Paulo")), c.getDataPagamento());
        assertEquals(1, pagoNoBanco(j, 2));
    }

    @Test
    @DisplayName("Desconto: alterar e remover em mês PENDENTE")
    void alterarERemover() {
        Jogador j = jogadorComLote();
        service.aplicarDesconto(j.getId(), 3, ANO, new BigDecimal("20"));
        assertDinheiro("35", service.aplicarDesconto(j.getId(), 3, ANO, new BigDecimal("15")).valorDevido());
        MesContribuicaoDTO dto = service.removerDesconto(j.getId(), 3, ANO);
        assertDinheiro("0", dto.desconto());
        assertDinheiro("50", dto.valorDevido());
    }

    @Test
    @DisplayName("Desconto: em mês PAGO ou D.M responde 409 com a mensagem da regra")
    void descontoSoEmPendente() {
        Jogador j = jogadorComLote();
        service.registrarPagamento(j.getId(), 1, ANO);
        service.marcarDm(j.getId(), 2, ANO);

        for (int m : new int[] {1, 2}) {
            RegraNegocioException e = assertThrows(RegraNegocioException.class,
                    () -> service.aplicarDesconto(j.getId(), m, ANO, BigDecimal.TEN));
            assertEquals("Desconto só pode ser aplicado em mês pendente.", e.getMessage());
            assertThrows(RegraNegocioException.class, () -> service.removerDesconto(j.getId(), m, ANO));
        }
    }

    @Test
    @DisplayName("Desconto de 100%: quita o mês (PAGO, R$ 0,00), guarda o desconto e é diferente do D.M")
    void descontoIntegral() {
        Jogador j = jogadorComLote();
        MesContribuicaoDTO dto = service.aplicarDesconto(j.getId(), 7, ANO, new BigDecimal("50"));

        assertEquals(SituacaoContribuicao.PAGO, dto.situacao());
        assertTrue(dto.descontoIntegral());
        assertFalse(dto.divida());
        Contribuicao c = mes(j, 7);
        assertDinheiro("0", c.getValor());
        assertDinheiro("50", c.getDesconto());
        assertNotNull(c.getDataPagamento());
        assertEquals(1, pagoNoBanco(j, 7));
    }

    @Test
    @DisplayName("Depois de PAGO o desconto fica travado; o estorno volta para PENDENTE e mantém o desconto")
    void estornoMantemDesconto() {
        Jogador j = jogadorComLote();
        service.aplicarDesconto(j.getId(), 8, ANO, new BigDecimal("20"));
        service.registrarPagamento(j.getId(), 8, ANO);
        assertThrows(RegraNegocioException.class, () -> service.aplicarDesconto(j.getId(), 8, ANO, BigDecimal.ONE));

        service.excluirPagamento(j.getId(), 8, ANO);

        Contribuicao c = mes(j, 8);
        assertEquals(SituacaoContribuicao.PENDENTE, c.getSituacao());
        assertDinheiro("20", c.getDesconto());
        assertDinheiro("50", c.getValor());
        assertNull(c.getDataPagamento());
        assertEquals(0, pagoNoBanco(j, 8));
        // A linha continua existindo (o estorno não apaga mais)
        assertEquals(12, contribuicaoRepository.findByAno(ANO).stream()
                .filter(x -> x.getJogadorId().equals(j.getId())).count());

        // Agora o desconto pode ser alterado
        assertDinheiro("40", service.aplicarDesconto(j.getId(), 8, ANO, BigDecimal.TEN).valorDevido());
    }

    @Test
    @DisplayName("Estorno de um Desc. 100%: volta a PENDENTE com R$ 0,00 devido e continua sem ser dívida")
    void estornoDescontoIntegral() {
        Jogador j = jogadorComLote();
        service.aplicarDesconto(j.getId(), 9, ANO, new BigDecimal("50"));
        service.excluirPagamento(j.getId(), 9, ANO);

        Contribuicao c = mes(j, 9);
        assertEquals(SituacaoContribuicao.PENDENTE, c.getSituacao());
        assertTrue(c.isDescontoIntegral());
        assertFalse(c.isDivida());
    }

    @Test
    @DisplayName("Estorno em mês PENDENTE ou sem registro não faz nada")
    void estornoSemPagamento() {
        Jogador j = jogadorComLote();
        assertEquals("OK", service.excluirPagamento(j.getId(), 10, ANO));
        assertEquals(SituacaoContribuicao.PENDENTE, mes(j, 10).getSituacao());
        assertEquals("OK", service.excluirPagamento(j.getId(), 10, 2098));
    }

    // --- Sincronização do "pago" ---

    @Test
    @DisplayName("pago sincronizado: PAGO e D.M = 1, PENDENTE = 0, e o banco recusa dessincronizar")
    void pagoSincronizado() {
        Jogador j = jogadorComLote();
        service.registrarPagamento(j.getId(), 1, ANO);
        service.marcarDm(j.getId(), 2, ANO);
        assertEquals(1, pagoNoBanco(j, 1));
        assertEquals(1, pagoNoBanco(j, 2));
        assertEquals(0, pagoNoBanco(j, 3));

        // Código antigo mexendo só no "pago": a situação prevalece ao gravar
        Contribuicao c = mes(j, 3);
        c.setPago(1);
        contribuicaoRepository.saveAndFlush(c);
        assertEquals(0, pagoNoBanco(j, 3));

        // Escrita direta no banco fora de sincronia: o CHECK recusa
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update contribuicao set pago = 1 where jogador_id = ? and mes = 3 and ano = ?", j.getId(), ANO));
    }

    // --- Avulso (RN23) ---

    @Test
    @DisplayName("Lote: goleiros e avulsos (isentos) não recebem; jogador comum recebe")
    void loteSemIsentos() {
        Jogador comum = jogador("Fulano Lote", "Meia");
        Jogador goleiro = jogador("Goleiro Lote", "Goleiro");
        Jogador goleiroReserva = jogador("Outro Goleiro", " goleiro reserva ");
        Jogador avulso = jogador("AVULSO Lote", "Zagueiro");
        Jogador avulsoAcento = jogador("Visitante Avúlso", "Meia");

        service.gerarLoteAnual(ANO);

        Map<Integer, Long> porJogador = contribuicaoRepository.findByAno(ANO).stream()
                .collect(java.util.stream.Collectors.groupingBy(Contribuicao::getJogadorId,
                        java.util.stream.Collectors.counting()));
        assertEquals(12L, porJogador.get(comum.getId()));
        assertNull(porJogador.get(goleiro.getId()));
        assertNull(porJogador.get(goleiroReserva.getId()));
        assertNull(porJogador.get(avulso.getId()));
        assertNull(porJogador.get(avulsoAcento.getId()));
    }

    private Jogador jogadorAdmitido(String nome, LocalDate admissao) {
        Jogador j = jogador(nome, "Meia");
        j.setDataAdmissao(admissao);
        return jogadorRepository.saveAndFlush(j);
    }

    private List<Integer> mesesNoAno(Jogador j) {
        em.flush();
        return contribuicaoRepository.findByJogadorIdAndAno(j.getId(), ANO).stream()
                .map(Contribuicao::getMes).sorted().toList();
    }

    @Test
    @DisplayName("Gerar lote: começa no mês de admissão; ano anterior = jan-dez; ano futuro = nada; sem duplicar")
    void loteRespeitaAdmissao() {
        Jogador abril = jogadorAdmitido("Admitido Abril", LocalDate.of(ANO, 4, 18));
        Jogador antigo = jogadorAdmitido("Admitido Antes", LocalDate.of(ANO - 2, 9, 1));
        Jogador futuro = jogadorAdmitido("Admitido Depois", LocalDate.of(ANO + 1, 2, 1));
        Jogador goleiro = jogador("Goleiro Admitido", "Goleiro");
        goleiro.setDataAdmissao(LocalDate.of(ANO, 1, 1));
        jogadorRepository.saveAndFlush(goleiro);

        // Mensalidade de ANO: R$ 60,00 desde janeiro (vigência do teste, desfeita no rollback)
        jdbc.update("insert into valor_mensalidade (ano, mes_inicio, valor) values (?, 1, 60.00)", ANO);
        service.gerarLoteAnual(ANO);

        assertEquals(java.util.stream.IntStream.rangeClosed(4, 12).boxed().toList(), mesesNoAno(abril));
        assertEquals(java.util.stream.IntStream.rangeClosed(1, 12).boxed().toList(), mesesNoAno(antigo));
        assertEquals(List.of(), mesesNoAno(futuro));
        assertEquals(List.of(), mesesNoAno(goleiro));
        assertDinheiro("60", mes(abril, 4).getMensalidade());

        // Rodar de novo não duplica nem mexe no que já existe (mês pago continua pago)
        service.registrarPagamento(abril.getId(), 4, ANO);
        service.gerarLoteAnual(ANO);
        assertEquals(9, mesesNoAno(abril).size());
        assertEquals(SituacaoContribuicao.PAGO, mes(abril, 4).getSituacao());
    }

    @Test
    @DisplayName("Os dois lotes (gerar-lote e RF30) gravam a mensalidade do valor vigente de cada mês")
    void lotesUsamValorVigente() {
        // Vigências do teste (desfeitas no rollback): R$ 73,45 desde janeiro e R$ 81,20 desde outubro de ANO
        jdbc.update("insert into valor_mensalidade (ano, mes_inicio, valor) values (?, 1, 73.45), (?, 10, 81.20)",
                ANO, ANO);
        Jogador anual = jogadorAdmitido("Lote Vigente Anual", LocalDate.of(ANO - 1, 5, 1));
        Jogador rf30 = jogadorAdmitido("Lote Vigente RF30", LocalDate.of(ANO, 8, 1));

        service.gerarLoteAnual(ANO);
        jdbc.update("delete from contribuicao where jogador_id = ? and ano = ?", rf30.getId(), ANO);
        assertEquals(java.util.stream.IntStream.rangeClosed(8, 12).boxed().toList(),
                service.gerarLoteDoJogador(rf30, ANO, 8));

        for (Jogador j : List.of(anual, rf30)) {
            for (Contribuicao c : contribuicaoRepository.findByJogadorIdAndAno(j.getId(), ANO)) {
                String esperado = c.getMes() >= 10 ? "81.20" : "73.45";
                assertDinheiro(esperado, c.getMensalidade());
                assertDinheiro(esperado, c.getValor());
                assertEquals(SituacaoContribuicao.PENDENTE, c.getSituacao());
            }
        }
        assertEquals(12, contribuicaoRepository.findByJogadorIdAndAno(anual.getId(), ANO).size());
    }

    @Test
    @DisplayName("Lote de ano anterior ao início da cobrança (2025): erro claro, nunca um lote vazio com sucesso")
    void loteAntesDoInicioDaCobranca() {
        Jogador j = jogadorAdmitido("Lote Sem Valor", LocalDate.of(2020, 1, 1));
        RegraNegocioException e = assertThrows(RegraNegocioException.class, () -> service.gerarLoteAnual(2025));
        assertEquals("A cobrança começa em Janeiro/2026: não há lote de mensalidades para 2025.", e.getMessage());
        // Chamado direto, o lote de um jogador continua dando o erro da V7 (2025 não tem valor cadastrado)
        RegraNegocioException v7 = assertThrows(RegraNegocioException.class, () -> service.gerarLoteDoJogador(j, 2025, 1));
        assertTrue(v7.getMessage().contains("Não há valor de mensalidade cadastrado para Janeiro/2025"), v7.getMessage());
        em.flush();
        assertEquals(List.of(), contribuicaoRepository.findByJogadorIdAndAno(j.getId(), 2025));
    }

    /** Grava um mês pendente para o jogador, como se tivesse vindo de um lote antigo. */
    private void contribuicaoAntiga(Jogador j) {
        Contribuicao antiga = new Contribuicao();
        antiga.setJogadorId(j.getId());
        antiga.setAno(ANO);
        antiga.setMes(1);
        antiga.setMensalidade(CINQUENTA);
        antiga.setValor(CINQUENTA);
        antiga.setSituacao(SituacaoContribuicao.PENDENTE);
        contribuicaoRepository.saveAndFlush(antiga);
    }

    @Test
    @DisplayName("Goleiros e avulsos: fora das duas matrizes e da busca, mas as contribuições continuam no banco")
    void matrizSemIsentos() {
        Jogador comum = jogadorComLote();
        Jogador avulso = jogador("Avulso Matriz", "Meia");
        Jogador goleiro = jogador("Goleiro Matriz", "Goleiro");
        goleiro.setApelido("Paredão");
        jogadorRepository.saveAndFlush(goleiro);
        contribuicaoAntiga(avulso);
        contribuicaoAntiga(goleiro);

        for (String busca : new String[] {"", "Goleiro Matriz", "Paredão", "Avulso Matriz"}) {
            List<Object[]> legada = service.obterMatrizContribuicoes(ANO, busca);
            assertTrue(legada.stream().noneMatch(l -> avulso.getId().equals(l[0])), "avulso, busca: " + busca);
            assertTrue(legada.stream().noneMatch(l -> goleiro.getId().equals(l[0])), "goleiro, busca: " + busca);

            List<LinhaContribuicaoDTO> detalhada = service.obterMatrizDetalhada(ANO, busca);
            assertTrue(detalhada.stream().noneMatch(l -> avulso.getId().equals(l.jogadorId())), "avulso, busca: " + busca);
            assertTrue(detalhada.stream().noneMatch(l -> goleiro.getId().equals(l.jogadorId())), "goleiro, busca: " + busca);
        }
        assertTrue(service.obterMatrizContribuicoes(ANO, "").stream().anyMatch(l -> comum.getId().equals(l[0])));
        assertTrue(service.obterMatrizDetalhada(ANO, "").stream().anyMatch(l -> comum.getId().equals(l.jogadorId())));

        // Nada foi apagado
        assertTrue(contribuicaoRepository.findByJogadorIdAndMesAndAno(avulso.getId(), 1, ANO).isPresent());
        assertTrue(contribuicaoRepository.findByJogadorIdAndMesAndAno(goleiro.getId(), 1, ANO).isPresent());
    }

    @Test
    @DisplayName("Matriz antiga: true para PAGO, D.M e Desc. 100%; detalhada traz situação e desconto")
    void matrizes() {
        Jogador j = jogadorComLote();
        service.registrarPagamento(j.getId(), 1, ANO);
        service.marcarDm(j.getId(), 2, ANO);
        service.aplicarDesconto(j.getId(), 3, ANO, new BigDecimal("50"));
        service.aplicarDesconto(j.getId(), 4, ANO, new BigDecimal("20"));

        Object[] linha = service.obterMatrizContribuicoes(ANO, "").stream()
                .filter(l -> j.getId().equals(l[0])).findFirst().orElseThrow();
        assertEquals(List.of(true, true, true, false, false), List.of(linha[2], linha[3], linha[4], linha[5], linha[6]));

        LinhaContribuicaoDTO det = service.obterMatrizDetalhada(ANO, "").stream()
                .filter(l -> j.getId().equals(l.jogadorId())).findFirst().orElseThrow();
        assertEquals(12, det.meses().size());
        assertEquals(SituacaoContribuicao.DM, det.meses().get(1).situacao());
        assertTrue(det.meses().get(2).descontoIntegral());
        assertDinheiro("30", det.meses().get(3).valorDevido());
    }

    @Test
    @DisplayName("Matriz detalhada: traz apelido e nome completo, e a busca acha pelos dois")
    void buscaPorNomeEApelido() {
        Jogador j = jogadorComLote();
        j.setNome("Joaquim José da Silva Xavier dos Santos Oliveira Júnior");
        j.setApelido("Tiradentes");
        jogadorRepository.saveAndFlush(j);

        for (String busca : new String[] {"tiraden", "XAVIER dos", "Joaquim"}) {
            List<LinhaContribuicaoDTO> achou = service.obterMatrizDetalhada(ANO, busca);
            LinhaContribuicaoDTO linha = achou.stream().filter(l -> j.getId().equals(l.jogadorId()))
                    .findFirst().orElse(null);
            assertNotNull(linha, "a busca \"" + busca + "\" deveria encontrar o jogador");
            assertEquals("Tiradentes", linha.apelido());
            assertEquals("Joaquim José da Silva Xavier dos Santos Oliveira Júnior", linha.nomeCompleto());
            assertEquals("Tiradentes", linha.nome());
        }
        assertTrue(service.obterMatrizContribuicoes(ANO, "Oliveira Jún").stream().anyMatch(l -> j.getId().equals(l[0])));
        assertTrue(service.obterMatrizDetalhada(ANO, "zzz-nao-existe").stream()
                .noneMatch(l -> j.getId().equals(l.jogadorId())));
    }

    @Test
    @DisplayName("podeJogar: avulso e goleiro sem nenhuma cobrança podem; jogador comum sem cobrança não")
    void podeJogarAvulso() {
        int ultimoMesExigido = ultimoMesExigidoHoje();
        assumeTrue(ultimoMesExigido >= 1, "de 1 a 10 de janeiro nenhum mês é exigido");

        assertTrue(service.podeJogar(jogador("AVULSO Jogo", "Meia").getId()));
        assertTrue(service.podeJogar(jogador("Goleiro Jogo", "Goleiro").getId()));
        assertFalse(service.podeJogar(jogador("Comum Jogo", "Meia").getId()));

        Jogador suspenso = jogador("Avulso Suspenso", "Meia");
        suspenso.setEstaSuspenso(true);
        jogadorRepository.saveAndFlush(suspenso);
        assertFalse(service.podeJogar(suspenso.getId()));
    }

    @Test
    @DisplayName("podeJogar: mês em D.M não é dívida; o mesmo mês PENDENTE é")
    void podeJogarComDm() {
        int ultimoMesExigido = ultimoMesExigidoHoje();
        assumeTrue(ultimoMesExigido >= 1, "de 1 a 10 de janeiro nenhum mês é exigido");
        int anoAtual = LocalDate.now(ZoneId.of("America/Sao_Paulo")).getYear();

        Jogador j = jogador("Comum DM", "Meia");
        for (int mes = 1; mes <= 12; mes++) {
            Contribuicao c = new Contribuicao();
            c.setJogadorId(j.getId());
            c.setAno(anoAtual);
            c.setMes(mes);
            c.setMensalidade(CINQUENTA);
            c.setValor(CINQUENTA);
            c.setSituacao(SituacaoContribuicao.PENDENTE);
            contribuicaoRepository.save(c);
        }
        contribuicaoRepository.flush();
        for (int mes = 2; mes <= 12; mes++) {
            service.registrarPagamento(j.getId(), mes, anoAtual);
        }
        assertFalse(service.podeJogar(j.getId()), "janeiro pendente é dívida");

        service.marcarDm(j.getId(), 1, anoAtual);
        assertTrue(service.podeJogar(j.getId()), "janeiro em D.M não é dívida");
    }

    @Test
    @DisplayName("podeJogar: pendências anteriores à admissão não impedem; admissão em ano futuro não deve nada")
    void podeJogarIgnoraMesesAnterioresAAdmissao() {
        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        Jogador j = jogador("Admitido agora", "Meia");
        j.setDataAdmissao(hoje.withDayOfMonth(1));
        jogadorRepository.saveAndFlush(j);
        for (int mes = 1; mes <= 12; mes++) {
            Contribuicao c = new Contribuicao();
            c.setJogadorId(j.getId());
            c.setAno(hoje.getYear());
            c.setMes(mes);
            c.setMensalidade(CINQUENTA);
            c.setValor(CINQUENTA);
            c.setSituacao(SituacaoContribuicao.PENDENTE);
            contribuicaoRepository.save(c);
        }
        contribuicaoRepository.flush();
        // Depois do dia 10 o mês da admissão já é exigido
        service.registrarPagamento(j.getId(), hoje.getMonthValue(), hoje.getYear());
        assertTrue(service.podeJogar(j.getId()));

        Jogador futuro = jogador("Admitido no futuro", "Meia");
        futuro.setDataAdmissao(LocalDate.of(hoje.getYear() + 1, 1, 1));
        jogadorRepository.saveAndFlush(futuro);
        assertTrue(service.podeJogar(futuro.getId()));
    }

    @Test
    @DisplayName("Matriz detalhada: mês anterior à admissão continua vindo, mas não é dívida")
    void matrizRespeitaAdmissao() {
        Jogador j = jogadorComLote();
        j.setDataAdmissao(LocalDate.of(ANO, 3, 15));
        jogadorRepository.saveAndFlush(j);

        LinhaContribuicaoDTO det = service.obterMatrizDetalhada(ANO, "").stream()
                .filter(l -> j.getId().equals(l.jogadorId())).findFirst().orElseThrow();
        assertEquals(SituacaoContribuicao.PENDENTE, det.meses().get(1).situacao());
        assertFalse(det.meses().get(1).divida(), "fevereiro é anterior à admissão");
        assertTrue(det.meses().get(2).divida(), "o mês da admissão é cobrado");

        // As respostas das ações do mês usam a mesma regra
        assertFalse(service.aplicarDesconto(j.getId(), 2, ANO, new BigDecimal("20")).divida());
        assertTrue(service.aplicarDesconto(j.getId(), 3, ANO, new BigDecimal("20")).divida());
    }

    private static int ultimoMesExigidoHoje() {
        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        return hoje.getDayOfMonth() <= 10 ? hoje.getMonthValue() - 1 : hoje.getMonthValue();
    }

    @Test
    @DisplayName("Recibo: D.M aparece como dispensa; pagamento com desconto mostra o desconto e o valor pago")
    void recibo() {
        Jogador j = jogadorComLote();
        service.marcarDm(j.getId(), 1, ANO);
        assertTrue(service.obterTextoRecibo(j.getId(), 1, ANO).contains("D.M"));

        service.aplicarDesconto(j.getId(), 2, ANO, new BigDecimal("20"));
        service.registrarPagamento(j.getId(), 2, ANO);
        String recibo = service.obterTextoRecibo(j.getId(), 2, ANO);
        assertTrue(recibo.contains("R$ 20,00"), recibo);
        assertTrue(recibo.contains("R$ 30,00"), recibo);
    }
}
