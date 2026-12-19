package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.InadimplenteDTO;
import br.com.cana.gestorcana_api.dto.InadimplenteDTO.MesDevidoDTO;
import br.com.cana.gestorcana_api.dto.RelatorioInadimplentesDTO;
import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.util.RegraCobranca;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * Relatório de inadimplentes com a consulta de verdade no gestorcana_test.
 * "Hoje" é sempre uma data fixa (nunca a data real), num ano sem dados reais.
 * Tudo é desfeito no final (@Transactional).
 */
@SpringBootTest
@Transactional // Rollback automático
class InadimplenciaIntegracaoTest {

    private static final int ANO = 2095;

    @Autowired
    private ContribuicaoRepository contribuicaoRepository;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private RegraCobranca regraCobranca;

    /** Serviço com "agora" fixo, dado em horário de Brasília (UTC-3). */
    private InadimplenciaService servicoEm(String dataHoraBrasilia) {
        Instant instante = Instant.parse(dataHoraBrasilia + "-03:00");
        return new InadimplenciaService(contribuicaoRepository, jogadorRepository, regraCobranca,
                Clock.fixed(instante, ZoneId.of("America/Sao_Paulo")));
    }

    private Jogador jogador(String nome, String apelido, String posicao, boolean ativo) {
        return jogador(nome, apelido, posicao, ativo, null);
    }

    private Jogador jogador(String nome, String apelido, String posicao, boolean ativo, String telefone) {
        Jogador j = new Jogador();
        j.setTelefone(telefone);
        j.setNome(nome);
        j.setApelido(apelido);
        j.setPosicao(posicao);
        j.setAtivo(ativo);
        return jogadorRepository.saveAndFlush(j);
    }

    private void contribuicao(Jogador j, int mes, SituacaoContribuicao situacao, String desconto) {
        Contribuicao c = new Contribuicao();
        c.setJogadorId(j.getId());
        c.setAno(ANO);
        c.setMes(mes);
        c.setMensalidade(new BigDecimal("50.00"));
        c.setDesconto(new BigDecimal(desconto));
        c.setSituacao(situacao);
        c.setValor(switch (situacao) {
            case PAGO -> c.getValorDevido();
            case DM -> new BigDecimal("0.00");
            case PENDENTE -> new BigDecimal("50.00");
        });
        contribuicaoRepository.saveAndFlush(c);
    }

    /**
     * Mensalidade de R$ 50,00:
     *  - Duda (gravada primeiro, id menor): novembro PENDENTE → 50;
     *  - Ana: setembro PAGO; outubro e novembro PENDENTE (100); dezembro PENDENTE (só vence no dia 10/12);
     *  - Bia: setembro PENDENTE com desconto de 100% (não conta); outubro em D.M (não conta);
     *    novembro PENDENTE com desconto de R$ 20,00 → 30;
     *  - Caio (nome "Zé Caio"): outubro PENDENTE → 50; novembro PAGO. Empata com a Duda: vem antes pelo apelido;
     *  - Eva: só dezembro PENDENTE;
     *  - goleiro, avulso e inativo: outubro e novembro PENDENTE (ficam de fora).
     * Telefones: Ana só com dígitos, Caio com o 55 na frente, Bia em branco, Duda sem telefone.
     */
    private void montarCenario() {
        Jogador duda = jogador("Maria Eduarda Inad", "Duda", "Lateral", true);
        Jogador ana = jogador("Ana Souza Inad", "Ana", "Meia", true, "19999998888");
        Jogador bia = jogador("Beatriz Inad", "Bia", "Zagueiro", true, "  ");
        Jogador caio = jogador("Zé Caio Inad", "Caio", "Atacante", true, "+55 (19) 98888-7777");
        Jogador eva = jogador("Eva Inad", "Eva", "Volante", true);
        Jogador goleiro = jogador("Gil Inad", "Gil", "Goleiro", true);
        Jogador avulso = jogador("Avulso Inad", "Avulso", "Meia", true);
        Jogador inativo = jogador("Ivo Inad", "Ivo", "Meia", false);

        contribuicao(duda, 11, SituacaoContribuicao.PENDENTE, "0");

        contribuicao(ana, 9, SituacaoContribuicao.PAGO, "0");
        contribuicao(ana, 10, SituacaoContribuicao.PENDENTE, "0");
        contribuicao(ana, 11, SituacaoContribuicao.PENDENTE, "0");
        contribuicao(ana, 12, SituacaoContribuicao.PENDENTE, "0");

        contribuicao(bia, 9, SituacaoContribuicao.PENDENTE, "50.00");
        contribuicao(bia, 10, SituacaoContribuicao.DM, "0");
        contribuicao(bia, 11, SituacaoContribuicao.PENDENTE, "20.00");

        contribuicao(caio, 10, SituacaoContribuicao.PENDENTE, "0");
        contribuicao(caio, 11, SituacaoContribuicao.PAGO, "0");

        contribuicao(eva, 12, SituacaoContribuicao.PENDENTE, "0");

        for (Jogador isento : List.of(goleiro, avulso, inativo)) {
            contribuicao(isento, 10, SituacaoContribuicao.PENDENTE, "0");
            contribuicao(isento, 11, SituacaoContribuicao.PENDENTE, "0");
        }
    }

    private static List<String> apelidos(RelatorioInadimplentesDTO r) {
        return r.inadimplentes().stream().map(InadimplenteDTO::apelido).toList();
    }

    @Test
    @DisplayName("08/12: até novembro; DM, 100%, isentos e inativos fora; desconto parcial; ordem por total e apelido")
    void ateNovembroNoDia8() {
        montarCenario();
        RelatorioInadimplentesDTO r = servicoEm(ANO + "-12-08T10:00:00").relatorio(null, null);

        assertEquals(ANO, r.ano());
        assertEquals(11, r.ateMes(), "no dia 08/12 o último mês vencido é novembro");
        assertEquals("Novembro/" + ANO, r.referencia());

        // Caio e Duda empatam em 50: pelo apelido (Caio vem antes, mesmo com o nome "Zé" e o id maior)
        assertEquals(List.of("Ana", "Caio", "Duda", "Bia"), apelidos(r));
        assertEquals(4, r.quantidadeInadimplentes());
        assertEquals(new BigDecimal("230.00"), r.totalDevido());

        InadimplenteDTO ana = r.inadimplentes().get(0);
        assertEquals("Ana Souza Inad", ana.nome());
        assertEquals("Out, Nov", ana.mesesAbreviados(), "dezembro ainda não venceu");
        assertEquals(2, ana.quantidadeMeses());
        assertEquals(new BigDecimal("100.00"), ana.totalDevido());

        // Bia: setembro com 100% e outubro em D.M não contam; novembro com desconto parcial
        InadimplenteDTO bia = r.inadimplentes().get(3);
        assertEquals("Nov", bia.mesesAbreviados());
        assertEquals(new BigDecimal("30.00"), bia.totalDevido());
        MesDevidoDTO nov = bia.meses().get(0);
        assertEquals(11, nov.mes());
        assertEquals(new BigDecimal("50.00"), nov.mensalidade());
        assertEquals(new BigDecimal("20.00"), nov.desconto());
        assertEquals(new BigDecimal("30.00"), nov.valorDevido());

        // Telefone principal formatado; vazio ou ausente fica nulo (célula em branco)
        assertEquals("(19) 99999-8888", ana.telefone());
        assertEquals("(19) 98888-7777", r.inadimplentes().get(1).telefone(), "o 55 da frente sai");
        assertNull(r.inadimplentes().get(2).telefone(), "Duda não tem telefone");
        assertNull(bia.telefone(), "telefone só com espaços");

        // A soma geral bate com a soma das linhas
        assertEquals(r.totalDevido(), r.inadimplentes().stream().map(InadimplenteDTO::totalDevido)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    @DisplayName("Regra do dia 10: no dia 10/12 dezembro ainda não venceu; no dia 11/12, já")
    void regraDoDia10() {
        montarCenario();
        assertEquals(11, servicoEm(ANO + "-12-10T23:59:00").relatorio(null, null).ateMes());

        RelatorioInadimplentesDTO r = servicoEm(ANO + "-12-11T00:01:00").relatorio(null, null);
        assertEquals(12, r.ateMes());
        assertEquals(List.of("Ana", "Caio", "Duda", "Eva", "Bia"), apelidos(r));
        assertEquals("Out, Nov, Dez", r.inadimplentes().get(0).mesesAbreviados());
        assertEquals(new BigDecimal("150.00"), r.inadimplentes().get(0).totalDevido());
        assertEquals(new BigDecimal("330.00"), r.totalDevido());
    }

    @Test
    @DisplayName("O fuso é o de São Paulo: 11/12 às 01h UTC ainda é dia 10 no Brasil")
    void fusoDeSaoPaulo() {
        montarCenario();
        InadimplenciaService s = new InadimplenciaService(contribuicaoRepository, jogadorRepository, regraCobranca,
                Clock.fixed(Instant.parse(ANO + "-12-11T01:00:00Z"), ZoneId.of("UTC")));
        assertEquals(11, s.relatorio(null, null).ateMes());
    }

    @Test
    @DisplayName("Até outubro: novembro não entra, nem no total")
    void ateOutubro() {
        montarCenario();
        RelatorioInadimplentesDTO r = servicoEm(ANO + "-12-08T10:00:00").relatorio(ANO, 10);

        assertEquals(List.of("Ana", "Caio"), apelidos(r));
        assertEquals("Out", r.inadimplentes().get(0).mesesAbreviados());
        assertEquals(new BigDecimal("100.00"), r.totalDevido());
    }

    @Test
    @DisplayName("Mês ainda não vencido e ano futuro → erro de validação")
    void mesNaoVencido() {
        montarCenario();
        InadimplenciaService s = servicoEm(ANO + "-12-08T10:00:00");

        ValidacaoException dez = assertThrows(ValidacaoException.class, () -> s.relatorio(ANO, 12));
        assertTrue(dez.getErros().get("ateMes").contains("Dezembro/" + ANO));
        assertTrue(dez.getErros().get("ateMes").contains("Escolha até Novembro/" + ANO));

        assertTrue(assertThrows(ValidacaoException.class, () -> s.relatorio(ANO + 1, null))
                .getErros().containsKey("ano"));
        assertTrue(assertThrows(ValidacaoException.class, () -> s.relatorio(ANO, 0))
                .getErros().containsKey("ateMes"));
    }

    @Test
    @DisplayName("De 1º a 10 de janeiro, o padrão é dezembro do ano anterior")
    void padraoNoComecoDoAno() {
        montarCenario();
        RelatorioInadimplentesDTO r = servicoEm((ANO + 1) + "-01-05T10:00:00").relatorio(null, null);
        assertEquals(ANO, r.ano());
        assertEquals(12, r.ateMes());
        assertEquals(5, r.quantidadeInadimplentes());
    }

    @Test
    @DisplayName("listarDividasVencidas (base da cobrança RF23) nunca conta mês não vencido")
    void consultaReaproveitavel() {
        montarCenario();
        InadimplenciaService s = servicoEm(ANO + "-12-08T10:00:00");

        List<InadimplenteDTO> dividas = s.listarDividasVencidas(ANO, 12);
        assertEquals(List.of("Ana", "Caio", "Duda", "Bia"), dividas.stream().map(InadimplenteDTO::apelido).toList());
        assertEquals(List.of(10, 11), dividas.get(0).meses().stream().map(MesDevidoDTO::mes).toList());

        assertTrue(s.listarDividasVencidas(ANO + 1, 12).isEmpty());
    }

    // --- Mês cobrável: a partir da admissão (bug do Alexsandro) ---

    private static final String HOJE = ANO + "-12-09T10:00:00"; // último mês vencido: novembro

    /** Admitido na data informada, com o lote antigo: janeiro a dezembro PENDENTE. */
    private Jogador comLoteAntigo(String apelido, LocalDate admissao) {
        Jogador j = jogador(apelido + " Admissao", apelido, "Lateral", true);
        j.setDataAdmissao(admissao);
        jogadorRepository.saveAndFlush(j);
        for (int mes = 1; mes <= 12; mes++) {
            contribuicao(j, mes, SituacaoContribuicao.PENDENTE, "0");
        }
        return j;
    }

    /** Confere os meses e o total do jogador; meses null = fora da lista. */
    private void conferir(String passo, Jogador j, String meses, String total) {
        contribuicaoRepository.flush();
        RelatorioInadimplentesDTO r = servicoEm(HOJE).relatorio(null, null);
        List<InadimplenteDTO> dele = r.inadimplentes().stream()
                .filter(i -> i.jogadorId().equals(j.getId())).toList();
        if (meses == null) {
            assertTrue(dele.isEmpty(), passo + ": não deveria estar na lista, mas veio " + dele);
            return;
        }
        assertEquals(1, dele.size(), passo + ": deveria estar na lista");
        assertEquals(meses, dele.get(0).mesesAbreviados(), passo);
        assertEquals(meses.split(", ").length, dele.get(0).quantidadeMeses(), passo);
        assertEquals(new BigDecimal(total), dele.get(0).totalDevido(), passo);
        assertEquals(new BigDecimal(total), dele.get(0).meses().stream().map(MesDevidoDTO::valorDevido)
                .reduce(BigDecimal.ZERO, BigDecimal::add), passo + ": o total é a soma dos meses mostrados");
    }

    @Test
    @DisplayName("Alexsandro: admitido em 01/09 com lote de jan a dez; paga e estorna (passos 1 a 5)")
    void casoAlexsandro() {
        Jogador alex = comLoteAntigo("Alexsandro", LocalDate.of(ANO, 9, 1));
        // Pagamento e estorno pelo serviço de verdade, o mesmo das telas
        ContribuicaoService contribuicoes = new ContribuicaoService(contribuicaoRepository, jogadorRepository, regraCobranca);
        int id = alex.getId();

        conferir("passo 1", alex, "Set, Out, Nov", "150.00");

        for (int mes = 9; mes <= 11; mes++) {
            contribuicoes.registrarPagamento(id, mes, ANO);
        }
        conferir("passo 2 (paga set, out e nov)", alex, null, null);

        contribuicoes.excluirPagamento(id, 10, ANO);
        contribuicoes.excluirPagamento(id, 11, ANO);
        conferir("passo 3 (estorna out e nov)", alex, "Out, Nov", "100.00");
        Contribuicao out = contribuicaoRepository.findByJogadorIdAndMesAndAno(id, 10, ANO).orElseThrow();
        assertEquals(SituacaoContribuicao.PENDENTE, out.getSituacao());
        assertEquals(0, out.getPago());
        assertNull(out.getDataPagamento());
        assertEquals(new BigDecimal("50.00"), out.getValorDevido());

        contribuicoes.excluirPagamento(id, 9, ANO);
        conferir("passo 4 (estorna set)", alex, "Set, Out, Nov", "150.00");

        contribuicoes.registrarPagamento(id, 9, ANO);
        conferir("passo 5 (paga set de novo)", alex, "Out, Nov", "100.00");

        // Nada foi apagado: janeiro a agosto continuam no banco, PENDENTE
        List<Contribuicao> todas = contribuicaoRepository.findByJogadorIdAndAno(id, ANO);
        assertEquals(12, todas.size());
        assertEquals(8, todas.stream().filter(c -> c.getMes() < 9)
                .filter(c -> c.getSituacao() == SituacaoContribuicao.PENDENTE).count());
    }

    @Test
    @DisplayName("Admissão: ano anterior ou sem data cobra de janeiro; no fim do mês cobra o mês; futura não cobra")
    void mesCobravelPelaAdmissao() {
        String janANov = "Jan, Fev, Mar, Abr, Mai, Jun, Jul, Ago, Set, Out, Nov";
        conferir("ano anterior", comLoteAntigo("Antigo", LocalDate.of(ANO - 1, 9, 1)), janANov, "550.00");
        conferir("sem data", comLoteAntigo("SemData", null), janANov, "550.00");
        conferir("último dia de outubro", comLoteAntigo("FimMes", LocalDate.of(ANO, 10, 31)), "Out, Nov", "100.00");
        conferir("dezembro (não vencido)", comLoteAntigo("Dezembro", LocalDate.of(ANO, 12, 1)), null, null);
        conferir("ano seguinte", comLoteAntigo("Futuro", LocalDate.of(ANO + 1, 1, 1)), null, null);
    }

    @Test
    @DisplayName("Cobrança (RF23) e total geral: meses anteriores à admissão também ficam de fora")
    void baseDaCobrancaRespeitaAdmissao() {
        comLoteAntigo("Alexsandro", LocalDate.of(ANO, 9, 1));
        InadimplenciaService s = servicoEm(HOJE);

        List<InadimplenteDTO> dividas = s.listarDividasVencidas(ANO, 12);
        assertEquals(List.of(9, 10, 11), dividas.get(0).meses().stream().map(MesDevidoDTO::mes).toList());
        assertEquals(new BigDecimal("150.00"), s.relatorio(null, null).totalDevido());
        assertTrue(s.listarDividasVencidas(ANO, 8).isEmpty(), "até agosto ele não deve nada");
    }

    @Test
    @DisplayName("Nome do arquivo: Inadimplentes_ate_AAAA-MM.xlsx")
    void nomeArquivo() {
        RelatorioInadimplentesDTO r = servicoEm(ANO + "-12-08T10:00:00").relatorio(ANO, 3);
        assertEquals("Inadimplentes_ate_" + ANO + "-03.xlsx", InadimplenciaService.nomeArquivo(r));
    }

    @Test
    @DisplayName("Formato do telefone: (19) 99999-9999, fixo com 8 dígitos, 55 na frente e número fora do padrão")
    void formatoDoTelefone() {
        assertEquals("(19) 99999-8888", InadimplenciaService.formatarTelefone("19999998888"));
        assertEquals("(19) 99999-8888", InadimplenciaService.formatarTelefone("(19) 99999-8888"));
        assertEquals("(19) 3333-4444", InadimplenciaService.formatarTelefone("1933334444"));
        assertEquals("(19) 99999-8888", InadimplenciaService.formatarTelefone("5519999998888"));
        assertEquals("99998888", InadimplenciaService.formatarTelefone(" 99998888 "));
        assertNull(InadimplenciaService.formatarTelefone(""));
        assertNull(InadimplenciaService.formatarTelefone(null));
    }
}
