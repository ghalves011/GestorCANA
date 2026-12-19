package br.com.cana.gestorcana_api.repository;

import br.com.cana.gestorcana_api.entity.Contribuicao;
import br.com.cana.gestorcana_api.entity.Jogador;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import br.com.cana.gestorcana_api.util.RegraJogador;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Testa a consulta no PostgreSQL de verdade, no banco local gestorcana_test (ver src/test/resources/application.properties). */
@SpringBootTest
@Transactional // Rollback automático
class ContribuicaoRepositoryTest {

    // Ano sem dados reais, para a contagem depender só do que o teste grava
    private static final int ANO = 2099;

    @Autowired
    private ContribuicaoRepository contribuicaoRepository;
    @Autowired
    private JogadorRepository jogadorRepository;
    @Autowired
    private RegraCobranca regraCobranca;

    private Jogador jogador(String nome, String posicao, boolean ativo) {
        Jogador j = new Jogador();
        j.setNome(nome);
        j.setPosicao(posicao);
        j.setAtivo(ativo);
        return jogadorRepository.saveAndFlush(j);
    }

    private Jogador jogador(String posicao, boolean ativo) {
        return jogador("Teste", posicao, ativo);
    }

    private Contribuicao cobranca(Jogador j, int mes, int pago) {
        Contribuicao c = new Contribuicao();
        c.setJogadorId(j.getId());
        c.setAno(ANO);
        c.setMes(mes);
        c.setMensalidade(new java.math.BigDecimal("50.00")); // não há mais mensalidade padrão na entidade
        c.setPago(pago);
        return contribuicaoRepository.saveAndFlush(c);
    }

    /** Mesmo caminho do resumo da virada: isentos calculados por RegraJogador. */
    private long contar(int ultimoMesVencido) {
        return contribuicaoRepository.contarPendentesVencidas(ANO, ultimoMesVencido,
                RegraJogador.idsIsentosMensalidade(jogadorRepository.findAll()), regraCobranca.inicioCobrancaEmMeses());
    }

    @Test
    @DisplayName("Pendências: goleiros são isentos e não entram na contagem")
    void goleirosNaoContam() {
        cobranca(jogador("Goleiro", true), 1, 0);
        cobranca(jogador(" GOLEIRO ", true), 1, 0);
        cobranca(jogador("goleiro reserva", true), 1, 0);
        assertEquals(0, contar(11));

        cobranca(jogador("Zagueiro", true), 1, 0);
        cobranca(jogador(null, true), 1, 0); // sem posição não é isento
        assertEquals(2, contar(11));
    }

    @Test
    @DisplayName("Pendências: avulsos (nome com \"avulso\", com ou sem acento) nunca contam")
    void avulsosNaoContam() {
        cobranca(jogador("AVULSO 1", "Zagueiro", true), 1, 0);
        cobranca(jogador("Visitante avúlso", "Meia", true), 1, 0);
        cobranca(jogador("Avulso", null, true), 2, 0);
        assertEquals(0, contar(11));

        // O apelido não conta: só o nome
        Jogador comApelido = new Jogador();
        comApelido.setNome("Fulano");
        comApelido.setApelido("Avulso");
        comApelido.setPosicao("Meia");
        cobranca(jogadorRepository.saveAndFlush(comApelido), 1, 0);
        assertEquals(1, contar(11));
    }

    @Test
    @DisplayName("Pendências: só não pagas, de ativos e até o último mês vencido")
    void soVencidasDeAtivos() {
        Jogador ativo = jogador("Meia", true);
        cobranca(ativo, 10, 1);
        cobranca(ativo, 11, 0);
        cobranca(ativo, 12, 0);
        cobranca(jogador("Meia", false), 11, 0);

        assertEquals(1, contar(11));
    }

    @Test
    @DisplayName("Pendências da virada: só contam os meses a partir da admissão")
    void mesesAnterioresAAdmissaoNaoContam() {
        Jogador setembro = jogador("Meia", true);
        setembro.setDataAdmissao(LocalDate.of(ANO, 9, 1));
        Jogador anoAnterior = jogador("Meia", true);
        anoAnterior.setDataAdmissao(LocalDate.of(ANO - 1, 12, 31));
        for (int mes = 1; mes <= 12; mes++) {
            cobranca(jogadorRepository.saveAndFlush(setembro), mes, 0);
            cobranca(jogadorRepository.saveAndFlush(anoAnterior), mes, 0);
        }
        assertEquals(3 + 11, contar(11)); // set, out, nov + jan a nov
        assertEquals(8, contar(8));       // só o do ano anterior
    }

    @Test
    @DisplayName("Pendências: D.M e desconto de 100% não são dívida (RN20/RN21); desconto parcial é")
    void dmEDescontoIntegralNaoContam() {
        Jogador j = jogador("Meia", true);

        Contribuicao dm = cobranca(j, 1, 0);
        dm.setSituacao(SituacaoContribuicao.DM);
        dm.setValor(BigDecimal.ZERO);
        contribuicaoRepository.saveAndFlush(dm);

        // Desconto de 100% num mês que voltou a PENDENTE (estorno)
        Contribuicao integral = cobranca(j, 2, 0);
        integral.setDesconto(integral.getMensalidade());
        contribuicaoRepository.saveAndFlush(integral);

        Contribuicao parcial = cobranca(j, 3, 0);
        parcial.setDesconto(new BigDecimal("20.00"));
        contribuicaoRepository.saveAndFlush(parcial);

        assertEquals(1, contar(11));
    }
}
