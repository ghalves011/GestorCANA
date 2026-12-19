package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.MesCaixaDTO;
import br.com.cana.gestorcana_api.dto.PrestacaoContasDTO;
import br.com.cana.gestorcana_api.dto.ResumoCaixaDTO;
import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import org.junit.jupiter.api.BeforeEach;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * Caixa com as consultas de verdade no gestorcana_test (somas no banco, RNF02).
 *
 * Como o saldo é acumulado desde o início e o banco de teste pode ter outros dados,
 * as contas são feitas pela DIFERENÇA: mede antes de gravar, grava os dados do cenário
 * (num ano sem dados reais) e confere quanto mudou. Tudo é desfeito no final (@Transactional).
 */
@SpringBootTest
@Transactional // Rollback automático
class CaixaIntegracaoTest {

    private static final int ANO = 2097;

    @Autowired
    private ContribuicaoRepository contribuicaoRepository;
    @Autowired
    private DespesaRepository despesaRepository;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private RegraCobranca regraCobranca;

    private CaixaService service;

    @BeforeEach
    void setUp() {
        // "Agora" = 15/01/(ANO+1): novembro e dezembro de ANO já estão finalizados
        Clock relogio = Clock.fixed(Instant.parse((ANO + 1) + "-01-15T12:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        service = new CaixaService(contribuicaoRepository, despesaRepository, jogadorRepository, regraCobranca, relogio);
    }

    // --- Montagem do cenário ---

    private Jogador jogador(String nome, String posicao, boolean ativo) {
        Jogador j = new Jogador();
        j.setNome(nome);
        j.setPosicao(posicao);
        j.setAtivo(ativo);
        return jogadorRepository.saveAndFlush(j);
    }

    private void contribuicao(Jogador j, int mes, SituacaoContribuicao situacao, String desconto, LocalDate dataPagamento) {
        contribuicao(j, ANO, mes, situacao, desconto, dataPagamento);
    }

    private void contribuicao(Jogador j, int ano, int mes, SituacaoContribuicao situacao, String desconto,
                              LocalDate dataPagamento) {
        Contribuicao c = new Contribuicao();
        c.setJogadorId(j.getId());
        c.setAno(ano);
        c.setMes(mes);
        c.setMensalidade(new BigDecimal("50.00"));
        c.setDesconto(new BigDecimal(desconto));
        c.setSituacao(situacao);
        c.setDataPagamento(dataPagamento);
        c.setValor(switch (situacao) {
            case PAGO -> c.getValorDevido();
            case DM -> new BigDecimal("0.00");
            case PENDENTE -> new BigDecimal("50.00");
        });
        contribuicaoRepository.saveAndFlush(c);
    }

    private void despesa(String nome, int quantidade, String unitario, LocalDate data) {
        Despesa d = new Despesa();
        d.setNome(nome);
        d.setData(data);
        d.setTipo(TipoDespesa.OUTROS);
        d.setDescricao("Teste do caixa");
        d.setQuantidade(quantidade);
        d.setValorUnitario(new BigDecimal(unitario));
        despesaRepository.saveAndFlush(d);
    }

    /**
     * Cenário (mensalidade de R$ 50,00). As entradas contam no MÊS DE REFERÊNCIA da contribuição,
     * qualquer que seja a data do pagamento:
     *  - Ana: novembro PAGO em 05/12 (entra em NOVEMBRO); dezembro PAGO adiantado em 02/11
     *    (entra em DEZEMBRO); março PAGO sem data (entra em MARÇO);
     *  - Bia: janeiro PAGO em 15/06 (entra em JANEIRO, não em junho); novembro PAGO com desconto
     *    de R$ 20,00 (R$ 30,00) em 08/11;
     *  - Caio: novembro com desconto de 100% (PAGO com R$ 0,00) em 03/11;
     *  - Duda: novembro PENDENTE (não entra no saldo);
     *  - Eva: novembro em D.M (R$ 0,00);
     *  - Goleiro: novembro PAGO em 02/11 (o dinheiro entra no caixa, mas ele não conta na prestação);
     *  - Avulso e inativo: novembro PENDENTE (fora das contagens);
     *  - Hugo: dezembro do ANO ANTERIOR pago em 10/01 deste ano (entra no ano anterior, no saldo anterior);
     *  - Despesas (pela data da despesa): 10/02 Rede 1 x 100,00; 05/11 Spray atleta 2 x 30,00;
     *    20/11 Bolsas 1 x 400,00.
     *
     * Entradas deste ano = 50 (jan) + 50 (mar) + 130 (nov: 50 + 30 + 0 + 0 + 50) + 50 (dez) = 280,00.
     * Saídas = 100 + 60 + 400 = 560,00. Diferença do ano = -280,00. Com a do Hugo, o saldo geral muda -230,00.
     */
    private void montarCenario() {
        Jogador ana = jogador("Ana Teste Caixa", "Meia", true);
        Jogador bia = jogador("Bia Teste Caixa", "Zagueiro", true);
        Jogador caio = jogador("Caio Teste Caixa", "Atacante", true);
        Jogador duda = jogador("Duda Teste Caixa", "Lateral", true);
        Jogador eva = jogador("Eva Teste Caixa", "Volante", true);
        Jogador goleiro = jogador("Gil Teste Caixa", "Goleiro", true);
        Jogador avulso = jogador("Avulso Teste Caixa", "Meia", true);
        Jogador inativo = jogador("Ivo Teste Caixa", "Meia", false);
        Jogador hugo = jogador("Hugo Teste Caixa", "Meia", true);

        contribuicao(ana, 11, SituacaoContribuicao.PAGO, "0", LocalDate.of(ANO, 12, 5));
        contribuicao(ana, 12, SituacaoContribuicao.PAGO, "0", LocalDate.of(ANO, 11, 2));
        contribuicao(ana, 3, SituacaoContribuicao.PAGO, "0", null);
        contribuicao(bia, 1, SituacaoContribuicao.PAGO, "0", LocalDate.of(ANO, 6, 15));
        contribuicao(bia, 11, SituacaoContribuicao.PAGO, "20.00", LocalDate.of(ANO, 11, 8));
        contribuicao(caio, 11, SituacaoContribuicao.PAGO, "50.00", LocalDate.of(ANO, 11, 3));
        contribuicao(duda, 11, SituacaoContribuicao.PENDENTE, "0", null);
        contribuicao(eva, 11, SituacaoContribuicao.DM, "0", null);
        contribuicao(goleiro, 11, SituacaoContribuicao.PAGO, "0", LocalDate.of(ANO, 11, 2));
        contribuicao(avulso, 11, SituacaoContribuicao.PENDENTE, "0", null);
        contribuicao(inativo, 11, SituacaoContribuicao.PENDENTE, "0", null);
        contribuicao(hugo, ANO - 1, 12, SituacaoContribuicao.PAGO, "0", LocalDate.of(ANO, 1, 10));

        despesa("Bolsas", 1, "400.00", LocalDate.of(ANO, 11, 20));
        despesa("Spray atleta", 2, "30.00", LocalDate.of(ANO, 11, 5));
        despesa("Rede", 1, "100.00", LocalDate.of(ANO, 2, 10));
    }

    // --- Saldo ---

    @Test
    @DisplayName("Saldo: soma PAGO (com desconto) e D.M (0), ignora PENDENTE e desconta as despesas")
    void saldo() {
        var antes = service.saldo();
        montarCenario();
        var depois = service.saldo();

        assertEquals(new BigDecimal("330.00"), depois.totalEntradas().subtract(antes.totalEntradas()));
        assertEquals(new BigDecimal("560.00"), depois.totalSaidas().subtract(antes.totalSaidas()));
        assertEquals(new BigDecimal("-230.00"), depois.saldo().subtract(antes.saldo()));
        assertEquals(depois.saldo().signum() < 0, depois.negativo());
    }

    // --- Resumo ---

    @Test
    @DisplayName("Resumo: entradas no mês de referência (atrasada, adiantada e sem data), saídas pela data da despesa")
    void resumoPorMesDeReferencia() {
        BigDecimal anteriorSemCenario = service.resumo(ANO).saldoAnterior();
        montarCenario();
        ResumoCaixaDTO r = service.resumo(ANO);
        BigDecimal anterior = r.saldoAnterior();

        // Dezembro do ano anterior pago em janeiro deste ano: fica no ano anterior
        assertEquals(new BigDecimal("50.00"), anterior.subtract(anteriorSemCenario));

        // Janeiro pago em junho: entra em janeiro; junho fica sem entrada
        MesCaixaDTO jan = r.meses().get(0);
        assertEquals(new BigDecimal("50.00"), jan.entradas());
        assertEquals(anterior.add(new BigDecimal("50.00")), jan.saldoAcumulado());
        assertEquals(new BigDecimal("0.00"), r.meses().get(5).entradas());

        MesCaixaDTO fev = r.meses().get(1);
        assertEquals(new BigDecimal("0.00"), fev.entradas());
        assertEquals(new BigDecimal("100.00"), fev.saidas());
        assertEquals(anterior.add(new BigDecimal("-50.00")), fev.saldoAcumulado());

        // PAGO sem data de pagamento: também pelo mês de referência (março)
        MesCaixaDTO mar = r.meses().get(2);
        assertEquals(new BigDecimal("50.00"), mar.entradas());
        assertEquals(anterior, mar.saldoAcumulado());

        // Novembro: Ana 50 (paga em 05/12) + Bia 30 + Caio 0 + goleiro 50 + D.M 0.
        // O dezembro da Ana, pago adiantado em 02/11, NÃO entra aqui.
        MesCaixaDTO nov = r.meses().get(10);
        assertEquals(new BigDecimal("130.00"), nov.entradas());
        assertEquals(new BigDecimal("460.00"), nov.saidas());
        assertEquals(new BigDecimal("-330.00"), nov.saldoMes());
        assertEquals(anterior.add(new BigDecimal("-330.00")), nov.saldoAcumulado());

        // Dezembro: a mensalidade de dezembro da Ana, paga adiantada em novembro
        MesCaixaDTO dez = r.meses().get(11);
        assertEquals(new BigDecimal("50.00"), dez.entradas());
        assertEquals(anterior.add(new BigDecimal("-280.00")), dez.saldoAcumulado());

        assertEquals(new BigDecimal("280.00"), r.totalEntradas());
        assertEquals(new BigDecimal("560.00"), r.totalSaidas());
        assertEquals(new BigDecimal("-280.00"), r.saldoAno());
        assertEquals(dez.saldoAcumulado(), r.saldoFinal());

        // O acumulado até o último ano aceito bate com o saldo geral calculado por outra consulta
        assertEquals(service.saldo().saldo(), service.resumo(CaixaService.ANO_MAXIMO).saldoFinal());
    }

    @Test
    @DisplayName("O saldo anterior do ano seguinte é o acumulado de dezembro")
    void saldoAnteriorEncadeado() {
        montarCenario();
        assertEquals(service.resumo(ANO).saldoFinal(), service.resumo(ANO + 1).saldoAnterior());
    }

    // --- Prestação de contas ---

    @Test
    @DisplayName("Prestação: 100% conta como adimplente; goleiro, avulso e inativo fora; despesas do mês em ordem de data")
    void prestacaoContas() {
        montarCenario();
        PrestacaoContasDTO p = service.prestacaoContas(ANO, 11);

        assertEquals(3, p.adimplentes(), "Ana (pagou em dezembro, mas o mês está PAGO), Bia e Caio (100%)");
        assertEquals(1, p.inadimplentes(), "só a Duda: avulso e inativo não contam");
        assertEquals(1, p.dm());
        assertEquals(new BigDecimal("460.00"), p.totalDespesas());
        assertEquals(2, p.despesas().size());
        assertEquals("Spray atleta", p.despesas().get(0).nome());
        assertEquals("Bolsas", p.despesas().get(1).nome());

        assertTrue(p.texto().contains("✅ Adimplentes: 3\n❌ Inadimplentes: 1\n🩹 D.M: 1\n"));
        assertTrue(p.texto().contains("• Spray atleta (2 un.): R$ 60,00\n• Bolsas: R$ 400,00\n"
                + "💰 *Total de despesas: R$ 460,00*"));
        assertFalse(p.texto().contains("Saldo"));
    }

    @Test
    @DisplayName("Prestação: mês anterior à admissão não conta como nada (nem pendente, nem pago, nem D.M)")
    void prestacaoIgnoraMesesAnterioresAAdmissao() {
        SituacaoContribuicao[] situacoes = SituacaoContribuicao.values();
        for (SituacaoContribuicao s : situacoes) {
            Jogador j = jogador("Admitido em setembro " + s, "Meia", true);
            j.setDataAdmissao(LocalDate.of(ANO, 9, 1));
            jogadorRepository.saveAndFlush(j);
            contribuicao(j, 8, s, "0", null);
            contribuicao(j, 9, s, "0", null);
        }
        Jogador antigo = jogador("Admitido no ano anterior", "Meia", true);
        antigo.setDataAdmissao(LocalDate.of(ANO - 1, 9, 1));
        jogadorRepository.saveAndFlush(antigo);
        contribuicao(antigo, 1, SituacaoContribuicao.PENDENTE, "0", null);

        PrestacaoContasDTO agosto = service.prestacaoContas(ANO, 8);
        assertEquals(0, agosto.adimplentes());
        assertEquals(0, agosto.inadimplentes());
        assertEquals(0, agosto.dm());

        PrestacaoContasDTO setembro = service.prestacaoContas(ANO, 9);
        assertEquals(1, setembro.adimplentes());
        assertEquals(1, setembro.inadimplentes());
        assertEquals(1, setembro.dm());

        assertEquals(1, service.prestacaoContas(ANO, 1).inadimplentes(), "admitido no ano anterior deve janeiro");
    }

    @Test
    @DisplayName("Prestação de um mês sem despesas e sem D.M")
    void prestacaoMesSemDespesas() {
        montarCenario();
        PrestacaoContasDTO p = service.prestacaoContas(ANO, 3);

        assertEquals(1, p.adimplentes()); // março da Ana
        assertEquals(0, p.dm());
        assertEquals(new BigDecimal("0.00"), p.totalDespesas());
        assertTrue(p.texto().contains("Nenhuma despesa registrada no mês.\n💰 *Total de despesas: R$ 0,00*"));
        assertFalse(p.texto().contains("D.M"));
    }
}
