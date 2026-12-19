package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.MesCaixaDTO;
import br.com.cana.gestorcana_api.dto.PrestacaoContasDTO;
import br.com.cana.gestorcana_api.dto.PrestacaoContasDTO.ItemDespesaPrestacaoDTO;
import br.com.cana.gestorcana_api.dto.ResumoCaixaDTO;
import br.com.cana.gestorcana_api.dto.SaldoCaixaDTO;
import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.SituacaoContribuicao;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.ContribuicaoRepository;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;
import br.com.cana.gestorcana_api.util.RegraCobranca;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Regras do caixa sem banco (Mockito): texto da prestação de contas, meses aceitos,
 * saldo negativo e acumulado mês a mês. As consultas de verdade estão no CaixaIntegracaoTest.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CaixaServiceTest {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    /** O modelo da tarefa, copiado exatamente como deve sair (emojis, espaços e quebras). */
    private static final String MODELO = """
            *Prestação de Contas – Novembro/2026* 🔵🔴

            Informamos a prestação de contas referente ao mês de novembro:

            👥 *Associados*
            ✅ Adimplentes: 24
            ❌ Inadimplentes: 22
            🩹 D.M: 3

            💸 *Despesas*
            • Manutenção do campo: R$ 1.060,00
            • Spray atleta (2 un.): R$ 60,00
            • Bolsas: R$ 400,00
            💰 *Total de despesas: R$ 1.520,00*

            🤝 Reforçamos a importância da contribuição de todos os associados para mantermos as despesas em dia e garantirmos a conservação do nosso campo.

            Atenciosamente,
            *Diretoria*""";

    @Mock
    private ContribuicaoRepository contribuicaoRepository;
    @Mock
    private DespesaRepository despesaRepository;
    @Mock
    private JogadorRepository jogadorRepository;

    private CaixaService service;

    /** "Agora" = 4 de dezembro de 2026, 10h em São Paulo. */
    @BeforeEach
    void setUp() {
        service = comAgora("2026-12-04T13:00:00Z");
        when(jogadorRepository.findAll()).thenReturn(List.of());
    }

    private CaixaService comAgora(String instanteUtc) {
        return new CaixaService(contribuicaoRepository, despesaRepository, jogadorRepository,
                new RegraCobranca("2026-01-01"), Clock.fixed(Instant.parse(instanteUtc), FUSO));
    }

    private static List<ItemDespesaPrestacaoDTO> despesasDoModelo() {
        return List.of(
                new ItemDespesaPrestacaoDTO("Manutenção do campo", 1, new BigDecimal("1060.00")),
                new ItemDespesaPrestacaoDTO("Spray atleta", 2, new BigDecimal("60.00")),
                new ItemDespesaPrestacaoDTO("Bolsas", 1, new BigDecimal("400.00")));
    }

    private static Despesa despesa(String nome, int quantidade, String unitario, LocalDate data) {
        Despesa d = new Despesa();
        d.setNome(nome);
        d.setQuantidade(quantidade);
        d.setValorUnitario(new BigDecimal(unitario));
        d.setData(data);
        d.setTipo(TipoDespesa.OUTROS);
        return d;
    }

    private static List<Object[]> linhas(Object[]... l) {
        return new ArrayList<>(List.of(l));
    }

    // --- Texto ---

    @Test
    @DisplayName("Texto exatamente igual ao modelo (emojis, negrito, R$ pt-BR, 'N un.' só acima de 1)")
    void textoIgualAoModelo() {
        String texto = CaixaService.montarTexto(2026, 11, 24, 22, 3, despesasDoModelo(), new BigDecimal("1520.00"));
        assertEquals(MODELO, texto);
    }

    @Test
    @DisplayName("Sem D.M: a linha do D.M não aparece")
    void semDmSemLinha() {
        String texto = CaixaService.montarTexto(2026, 11, 24, 22, 0, despesasDoModelo(), new BigDecimal("1520.00"));
        assertFalse(texto.contains("D.M"));
        assertEquals(MODELO.replace("🩹 D.M: 3\n", ""), texto);
    }

    @Test
    @DisplayName("Mês sem despesas: 'Nenhuma despesa registrada no mês.' e total R$ 0,00")
    void mesSemDespesas() {
        String texto = CaixaService.montarTexto(2026, 3, 10, 5, 0, List.of(), BigDecimal.ZERO);
        assertTrue(texto.startsWith("*Prestação de Contas – Março/2026* 🔵🔴\n\n"
                + "Informamos a prestação de contas referente ao mês de março:\n"));
        assertTrue(texto.contains("💸 *Despesas*\nNenhuma despesa registrada no mês.\n💰 *Total de despesas: R$ 0,00*\n"));
        assertFalse(texto.contains("• "));
    }

    // --- Prestação de contas ---

    @Test
    @DisplayName("Contagens por situação: PAGO (com desconto de 100%) = adimplente, PENDENTE = inadimplente, DM = D.M")
    void contagens() {
        when(contribuicaoRepository.contarSituacoesDoMes(eq(2026), eq(11), anyCollection(), eq(2026 * 12 + 1))).thenReturn(linhas(
                new Object[] {SituacaoContribuicao.PAGO, 24L},
                new Object[] {SituacaoContribuicao.PENDENTE, 22L},
                new Object[] {SituacaoContribuicao.DM, 3L}));
        when(despesaRepository.findByDataBetweenOrderByDataAscIdAsc(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(List.of(
                        despesa("Manutenção do campo", 1, "1060.00", LocalDate.of(2026, 11, 2)),
                        despesa("Spray atleta", 2, "30.00", LocalDate.of(2026, 11, 10)),
                        despesa("Bolsas", 1, "400.00", LocalDate.of(2026, 11, 20))));
        when(despesaRepository.somarTotalEntre(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(new BigDecimal("1520.00"));

        PrestacaoContasDTO p = service.prestacaoContas(2026, 11);

        assertEquals(24, p.adimplentes());
        assertEquals(22, p.inadimplentes());
        assertEquals(3, p.dm());
        assertEquals("Novembro/2026", p.referencia());
        assertEquals(new BigDecimal("1520.00"), p.totalDespesas());
        assertEquals(MODELO, p.texto());
    }

    @Test
    @DisplayName("Mês atual e meses futuros são recusados; o mês anterior é aceito")
    void soMesesFinalizados() {
        when(contribuicaoRepository.contarSituacoesDoMes(anyInt(), anyInt(), anyCollection(), anyInt())).thenReturn(linhas());
        when(despesaRepository.somarTotalEntre(any(), any())).thenReturn(BigDecimal.ZERO);

        ValidacaoException atual = assertThrows(ValidacaoException.class, () -> service.prestacaoContas(2026, 12));
        assertEquals(CaixaService.MSG_MES_NAO_FINALIZADO, atual.getErros().get("mes"));
        assertThrows(ValidacaoException.class, () -> service.prestacaoContas(2027, 1));

        assertDoesNotThrow(() -> service.prestacaoContas(2026, 11));
        assertDoesNotThrow(() -> service.prestacaoContas(2025, 12));
    }

    @Test
    @DisplayName("O mês atual é o de São Paulo: 1º/12 às 01h UTC ainda é novembro no Brasil")
    void mesAtualNoFusoDoBrasil() {
        CaixaService noite = comAgora("2026-12-01T01:00:00Z"); // 30/11 às 22h em São Paulo
        assertThrows(ValidacaoException.class, () -> noite.prestacaoContas(2026, 11));
    }

    @Test
    @DisplayName("Mês fora de 1 a 12 e ano fora da faixa → erro de validação")
    void parametrosInvalidos() {
        assertEquals(CaixaService.MSG_MES_INVALIDO,
                assertThrows(ValidacaoException.class, () -> service.prestacaoContas(2026, 0)).getErros().get("mes"));
        assertThrows(ValidacaoException.class, () -> service.prestacaoContas(2026, 13));
        assertTrue(assertThrows(ValidacaoException.class, () -> service.resumo(1999)).getErros().containsKey("ano"));
        assertThrows(ValidacaoException.class, () -> service.prestacaoContas(2101, 1));
    }

    // --- Saldo ---

    @Test
    @DisplayName("Saldo = entradas - saídas; negativo é marcado para aparecer em vermelho")
    void saldoNegativo() {
        when(contribuicaoRepository.somarEntradas()).thenReturn(new BigDecimal("100"));
        when(despesaRepository.somarTotal()).thenReturn(new BigDecimal("150.0000"));

        SaldoCaixaDTO s = service.saldo();

        assertEquals(new BigDecimal("100.00"), s.totalEntradas());
        assertEquals(new BigDecimal("150.00"), s.totalSaidas());
        assertEquals(new BigDecimal("-50.00"), s.saldo());
        assertTrue(s.negativo());
    }

    @Test
    @DisplayName("Saldo zero ou positivo não é negativo")
    void saldoPositivo() {
        when(contribuicaoRepository.somarEntradas()).thenReturn(new BigDecimal("150.00"));
        when(despesaRepository.somarTotal()).thenReturn(new BigDecimal("150.00"));
        assertFalse(service.saldo().negativo());
    }

    // --- Resumo ---

    @Test
    @DisplayName("Resumo: saldo do mês e acumulado mês a mês a partir do saldo anterior ao ano")
    void acumuladoMesAMes() {
        when(contribuicaoRepository.somarEntradasAntesDoAno(2026)).thenReturn(new BigDecimal("1000.00"));
        when(despesaRepository.somarTotalAntesDe(LocalDate.of(2026, 1, 1))).thenReturn(new BigDecimal("300.00"));
        when(contribuicaoRepository.somarEntradasPorMes(2026)).thenReturn(linhas(
                new Object[] {1, new BigDecimal("200.00")},
                new Object[] {3, new BigDecimal("50.00")}));
        when(despesaRepository.somarTotalPorMes(2026)).thenReturn(linhas(
                new Object[] {2, new BigDecimal("500.00")},
                new Object[] {3, new BigDecimal("20.00")}));

        ResumoCaixaDTO r = service.resumo(2026);

        assertEquals(new BigDecimal("700.00"), r.saldoAnterior());
        assertEquals(12, r.meses().size());

        MesCaixaDTO jan = r.meses().get(0);
        assertEquals("Janeiro", jan.nomeMes());
        assertEquals(new BigDecimal("200.00"), jan.saldoMes());
        assertEquals(new BigDecimal("900.00"), jan.saldoAcumulado());

        MesCaixaDTO fev = r.meses().get(1);
        assertEquals(new BigDecimal("0.00"), fev.entradas());
        assertEquals(new BigDecimal("-500.00"), fev.saldoMes());
        assertEquals(new BigDecimal("400.00"), fev.saldoAcumulado());

        MesCaixaDTO mar = r.meses().get(2);
        assertEquals(new BigDecimal("30.00"), mar.saldoMes());
        assertEquals(new BigDecimal("430.00"), mar.saldoAcumulado());

        // Meses sem movimento repetem o acumulado
        assertEquals(new BigDecimal("430.00"), r.meses().get(11).saldoAcumulado());
        assertEquals(new BigDecimal("0.00"), r.meses().get(11).saldoMes());

        assertEquals(new BigDecimal("250.00"), r.totalEntradas());
        assertEquals(new BigDecimal("520.00"), r.totalSaidas());
        assertEquals(new BigDecimal("-270.00"), r.saldoAno());
        assertEquals(new BigDecimal("430.00"), r.saldoFinal());
    }

    @Test
    @DisplayName("Moeda pt-BR com espaço comum, inclusive milhar e negativo")
    void formatoMoeda() {
        assertEquals("R$ 1.060,00", CaixaService.formatarMoeda(new BigDecimal("1060")));
        assertEquals("R$ 0,00", CaixaService.formatarMoeda(null));
        assertEquals("R$ 1.234.567,89", CaixaService.formatarMoeda(new BigDecimal("1234567.89")));
        assertEquals("-R$ 50,00", CaixaService.formatarMoeda(new BigDecimal("-50")));
    }
}
