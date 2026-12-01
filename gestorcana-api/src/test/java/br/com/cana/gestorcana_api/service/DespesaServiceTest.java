package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.DespesaDTO;
import br.com.cana.gestorcana_api.dto.DespesaRequestDTO;
import br.com.cana.gestorcana_api.dto.TipoDespesaDTO;
import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DespesaServiceTest {

    @Mock
    private DespesaRepository repository;

    private DespesaService service;

    // 01/12/2026 às 23:30 em Brasília = 02/12/2026 02:30 em UTC.
    // O relógio está em UTC de propósito, como o container: para o servidor já é dia 02,
    // mas "hoje" para a regra RN07 continua sendo 01/12 (fuso de São Paulo).
    private static final Clock RELOGIO_UTC_NOITE = Clock.fixed(Instant.parse("2026-12-02T02:30:00Z"), ZoneOffset.UTC);
    private static final LocalDate HOJE_SP = LocalDate.of(2026, 12, 1);
    private static final LocalDate AMANHA_SP = LocalDate.of(2026, 12, 2);

    @BeforeEach
    void setUp() {
        service = new DespesaService(repository, RELOGIO_UTC_NOITE);
        // saveAndFlush devolve a própria despesa, já com id
        when(repository.saveAndFlush(any(Despesa.class))).thenAnswer(inv -> {
            Despesa d = inv.getArgument(0);
            if (d.getId() == null) {
                d.setId(1);
            }
            return d;
        });
    }

    private DespesaRequestDTO dados(TipoDespesa tipo, String descricao, LocalDate data) {
        return new DespesaRequestDTO("Bolas", descricao, data, tipo, 3, new BigDecimal("120.00"));
    }

    private Despesa existente(int id) {
        Despesa d = new Despesa();
        d.setId(id);
        d.setNome("Antiga");
        d.setData(HOJE_SP);
        d.setTipo(TipoDespesa.UNIFORMES);
        d.setQuantidade(1);
        d.setValorUnitario(new BigDecimal("10.00"));
        return d;
    }

    // --- RF16: total ---

    @Test
    @DisplayName("RF16: total = 3 x R$ 120,00 = R$ 360,00")
    void totalTresBolas() {
        DespesaDTO salva = service.criar(dados(TipoDespesa.MATERIAL_ESPORTIVO, null, HOJE_SP));
        assertEquals(new BigDecimal("360.00"), salva.total());
    }

    @Test
    @DisplayName("RF16: total em BigDecimal sem erro de arredondamento (3 x 0,10 = 0,30)")
    void totalSemErroDeDouble() {
        Despesa d = new Despesa();
        d.setQuantidade(3);
        d.setValorUnitario(new BigDecimal("0.10"));
        assertEquals(new BigDecimal("0.30"), d.calcularTotal());
    }

    @Test
    @DisplayName("Valor digitado sem centavos é gravado com 2 casas (120 → 120.00)")
    void valorComDuasCasas() {
        DespesaDTO salva = service.criar(new DespesaRequestDTO("Bolas", null, HOJE_SP,
                TipoDespesa.MATERIAL_ESPORTIVO, 3, new BigDecimal("120")));
        assertEquals("120.00", salva.valorUnitario().toPlainString());
        assertEquals("360.00", salva.total().toPlainString());
    }

    // --- RN05: descrição obrigatória para OUTROS ---

    @Test
    @DisplayName("RN05: OUTROS sem descrição → erro no campo descricao, nada gravado")
    void outrosSemDescricao() {
        ValidacaoException e = assertThrows(ValidacaoException.class,
                () -> service.criar(dados(TipoDespesa.OUTROS, null, HOJE_SP)));
        assertTrue(e.getErros().containsKey("descricao"));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("RN05: OUTROS com descrição só de espaços → erro")
    void outrosDescricaoEmBranco() {
        ValidacaoException e = assertThrows(ValidacaoException.class,
                () -> service.criar(dados(TipoDespesa.OUTROS, "   ", HOJE_SP)));
        assertTrue(e.getErros().containsKey("descricao"));
    }

    @Test
    @DisplayName("RN05: OUTROS com descrição → grava")
    void outrosComDescricao() {
        DespesaDTO salva = service.criar(dados(TipoDespesa.OUTROS, "  Cadeado do vestiário ", HOJE_SP));
        assertEquals("Cadeado do vestiário", salva.descricao());
    }

    @Test
    @DisplayName("RN05: nos outros tipos a descrição é opcional; texto vazio vira null")
    void descricaoOpcional() {
        DespesaDTO salva = service.criar(dados(TipoDespesa.UNIFORMES, "  ", HOJE_SP));
        assertNull(salva.descricao());
    }

    // --- RN07: data não futura, no fuso de São Paulo ---

    @Test
    @DisplayName("RN07: data de amanhã (São Paulo) → erro, mesmo com o servidor em UTC")
    void dataDeAmanha() {
        ValidacaoException e = assertThrows(ValidacaoException.class,
                () -> service.criar(dados(TipoDespesa.UNIFORMES, null, AMANHA_SP)));
        assertTrue(e.getErros().containsKey("data"));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("RN07: hoje em São Paulo é aceito, mesmo que em UTC já seja amanhã")
    void hojeEmSaoPauloAceito() {
        assertEquals(HOJE_SP, service.hoje());
        assertDoesNotThrow(() -> service.criar(dados(TipoDespesa.UNIFORMES, null, HOJE_SP)));
    }

    @Test
    @DisplayName("RN07: data passada é aceita")
    void dataPassada() {
        assertDoesNotThrow(() -> service.criar(dados(TipoDespesa.UNIFORMES, null, LocalDate.of(2025, 1, 15))));
    }

    @Test
    @DisplayName("OUTROS sem descrição e data futura → os dois erros juntos")
    void doisErrosJuntos() {
        ValidacaoException e = assertThrows(ValidacaoException.class,
                () -> service.criar(dados(TipoDespesa.OUTROS, null, AMANHA_SP)));
        assertEquals(2, e.getErros().size());
    }

    // --- RF14 / RF15 ---

    @Test
    @DisplayName("RF14: alterar despesa inexistente → vazio (404), nada gravado")
    void alterarInexistente() {
        when(repository.findById(99)).thenReturn(Optional.empty());
        assertTrue(service.atualizar(99, dados(TipoDespesa.UNIFORMES, null, HOJE_SP)).isEmpty());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("RF14: alterar despesa existente troca os campos e devolve o novo total")
    void alterarExistente() {
        when(repository.findById(7)).thenReturn(Optional.of(existente(7)));
        DespesaDTO alterada = service.atualizar(7, dados(TipoDespesa.MATERIAL_ESPORTIVO, null, HOJE_SP)).orElseThrow();
        assertEquals(7, alterada.id());
        assertEquals("Bolas", alterada.nome());
        assertEquals(TipoDespesa.MATERIAL_ESPORTIVO, alterada.tipo());
        assertEquals(new BigDecimal("360.00"), alterada.total());
    }

    @Test
    @DisplayName("RF14: alterar com data futura → erro, nada gravado")
    void alterarComDataFutura() {
        when(repository.findById(7)).thenReturn(Optional.of(existente(7)));
        assertThrows(ValidacaoException.class,
                () -> service.atualizar(7, dados(TipoDespesa.UNIFORMES, null, AMANHA_SP)));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("RF15: excluir despesa inexistente → false (404)")
    void excluirInexistente() {
        when(repository.existsById(99)).thenReturn(false);
        assertFalse(service.excluir(99));
        verify(repository, never()).deleteById(any());
    }

    @Test
    @DisplayName("RF15/RN14: excluir despesa existente → exclusão física")
    void excluirExistente() {
        when(repository.existsById(7)).thenReturn(true);
        assertTrue(service.excluir(7));
        verify(repository).deleteById(7);
    }

    // --- Listagem ---

    @Test
    @DisplayName("Listar sem filtro → mês atual de São Paulo (dezembro, não janeiro do ano seguinte)")
    void listarMesAtual() {
        when(repository.findByDataBetweenOrderByDataDescIdDesc(any(), any())).thenReturn(List.of());
        service.listar(null, null);
        verify(repository).findByDataBetweenOrderByDataDescIdDesc(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    }

    @Test
    @DisplayName("Listar só com o início → até o fim daquele mês")
    void listarSoInicio() {
        when(repository.findByDataBetweenOrderByDataDescIdDesc(any(), any())).thenReturn(List.of());
        service.listar(LocalDate.of(2026, 2, 10), null);
        verify(repository).findByDataBetweenOrderByDataDescIdDesc(LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 28));
    }

    @Test
    @DisplayName("Listar com início depois do fim → erro no campo fim")
    void listarPeriodoInvertido() {
        ValidacaoException e = assertThrows(ValidacaoException.class,
                () -> service.listar(LocalDate.of(2026, 5, 1), LocalDate.of(2026, 4, 1)));
        assertTrue(e.getErros().containsKey("fim"));
    }

    @Test
    @DisplayName("Listar devolve cada item já com o total")
    void listarComTotal() {
        Despesa d = existente(3);
        d.setQuantidade(3);
        d.setValorUnitario(new BigDecimal("120.00"));
        when(repository.findByDataBetweenOrderByDataDescIdDesc(any(), any())).thenReturn(List.of(d));
        List<DespesaDTO> lista = service.listar(null, null);
        assertEquals(new BigDecimal("360.00"), lista.get(0).total());
        assertEquals("Uniformes", lista.get(0).tipoRotulo());
    }

    @Test
    @DisplayName("RN08: tipos com valor e rótulo, na ordem do enum")
    void tipos() {
        List<TipoDespesaDTO> tipos = service.listarTipos();
        assertEquals(7, tipos.size());
        assertEquals(new TipoDespesaDTO("MATERIAL_ESPORTIVO", "Material esportivo"), tipos.get(0));
        assertEquals(new TipoDespesaDTO("MANUTENCAO_CAMPO", "Manutenção do campo"), tipos.get(2));
        assertEquals(new TipoDespesaDTO("OUTROS", "Outros"), tipos.get(6));
    }
}
