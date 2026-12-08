package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.DespesaDTO;
import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO;
import br.com.cana.gestorcana_api.dto.RelatorioDespesasDTO.SubtotalTipoDespesaDTO;
import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Relatório de despesas (RF17, RF18) com as consultas de verdade no gestorcana_test.
 * O cenário fica num ano sem dados reais; tudo é desfeito no final (@Transactional).
 */
@SpringBootTest
@Transactional // Rollback automático
class RelatorioDespesaIntegracaoTest {

    private static final int ANO = 2096;

    @Autowired
    private DespesaRepository despesaRepository;
    @Autowired
    private RelatorioDespesaService service;

    private void despesa(String nome, TipoDespesa tipo, int quantidade, String unitario, LocalDate data) {
        Despesa d = new Despesa();
        d.setNome(nome);
        d.setData(data);
        d.setTipo(tipo);
        d.setDescricao(tipo == TipoDespesa.OUTROS ? "Teste do relatório" : null);
        d.setQuantidade(quantidade);
        d.setValorUnitario(new BigDecimal(unitario));
        despesaRepository.saveAndFlush(d);
    }

    /**
     * Março: Água 01/03 (10 x 2,50 = 25), Rede 05/03 (1.000), Cal 10/03 (2 x 30 = 60),
     * Bolas 20/03 (3 x 120 = 360), Taxa 31/03 (15) → 1.460,00; Manutenção do campo = 1.060,00.
     * No ano, fora de março: Juiz 28/02 (100) e Uniforme 01/04 (500) → 2.060,00.
     * Fora do ano: 31/12 do ano anterior (70). Gravadas fora de ordem de propósito.
     */
    private void montarCenario() {
        despesa("Bolas", TipoDespesa.MATERIAL_ESPORTIVO, 3, "120.00", LocalDate.of(ANO, 3, 20));
        despesa("Rede", TipoDespesa.MANUTENCAO_CAMPO, 1, "1000.00", LocalDate.of(ANO, 3, 5));
        despesa("Taxa da liga", TipoDespesa.TAXAS_SERVICOS, 1, "15.00", LocalDate.of(ANO, 3, 31));
        despesa("Água", TipoDespesa.BEBIDAS_ALIMENTACAO, 10, "2.50", LocalDate.of(ANO, 3, 1));
        despesa("Cal", TipoDespesa.MANUTENCAO_CAMPO, 2, "30.00", LocalDate.of(ANO, 3, 10));
        despesa("Uniforme", TipoDespesa.UNIFORMES, 1, "500.00", LocalDate.of(ANO, 4, 1));
        despesa("Juiz", TipoDespesa.TAXAS_SERVICOS, 1, "100.00", LocalDate.of(ANO, 2, 28));
        despesa("Diversos", TipoDespesa.OUTROS, 1, "70.00", LocalDate.of(ANO - 1, 12, 31));
    }

    private static BigDecimal somaListada(RelatorioDespesasDTO r) {
        return r.despesas().stream().map(DespesaDTO::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal somaSubtotais(RelatorioDespesasDTO r) {
        return r.subtotais().stream().map(SubtotalTipoDespesaDTO::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName("Mês: lista em ordem de data, subtotal por tipo e total = soma das listadas")
    void mes() {
        montarCenario();
        RelatorioDespesasDTO r = service.relatorio(ANO, 3, null);

        assertEquals(RelatorioDespesaService.PERIODO_MES, r.periodo());
        assertEquals("Março/" + ANO, r.descricao());
        assertNull(r.tipo());
        assertEquals(List.of("Água", "Rede", "Cal", "Bolas", "Taxa da liga"),
                r.despesas().stream().map(DespesaDTO::nome).toList());
        assertEquals("Bebidas e alimentação", r.despesas().get(0).tipoRotulo());
        assertEquals(new BigDecimal("25.00"), r.despesas().get(0).total());

        assertEquals(5, r.quantidade());
        assertEquals(new BigDecimal("1460.00"), r.total());
        assertEquals(somaListada(r), r.total(), "total = soma das despesas listadas");
        assertEquals(r.total(), somaSubtotais(r));

        // Subtotal por tipo (RF18), do maior para o menor
        assertEquals(4, r.subtotais().size());
        SubtotalTipoDespesaDTO manutencao = r.subtotais().get(0);
        assertEquals(TipoDespesa.MANUTENCAO_CAMPO, manutencao.tipo());
        assertEquals("Manutenção do campo", manutencao.tipoRotulo());
        assertEquals(2, manutencao.quantidade());
        assertEquals(new BigDecimal("1060.00"), manutencao.total());
        assertEquals(List.of(TipoDespesa.MANUTENCAO_CAMPO, TipoDespesa.MATERIAL_ESPORTIVO,
                        TipoDespesa.BEBIDAS_ALIMENTACAO, TipoDespesa.TAXAS_SERVICOS),
                r.subtotais().stream().map(SubtotalTipoDespesaDTO::tipo).toList());
    }

    @Test
    @DisplayName("Filtro de tipo: só as despesas do tipo, com o total e o subtotal só dele")
    void filtroTipo() {
        montarCenario();
        RelatorioDespesasDTO r = service.relatorio(ANO, 3, TipoDespesa.MANUTENCAO_CAMPO);

        assertEquals(TipoDespesa.MANUTENCAO_CAMPO, r.tipo());
        assertEquals("Manutenção do campo", r.tipoRotulo());
        assertEquals(List.of("Rede", "Cal"), r.despesas().stream().map(DespesaDTO::nome).toList());
        assertEquals(new BigDecimal("1060.00"), r.total());
        assertEquals(somaListada(r), r.total());
        assertEquals(1, r.subtotais().size());

        // Tipo sem despesa no período: lista vazia e total zero
        RelatorioDespesasDTO vazio = service.relatorio(ANO, 3, TipoDespesa.UNIFORMES);
        assertTrue(vazio.despesas().isEmpty());
        assertTrue(vazio.subtotais().isEmpty());
        assertEquals(new BigDecimal("0.00"), vazio.total());
    }

    @Test
    @DisplayName("Ano inteiro: de 01/01 a 31/12, sem o ano anterior")
    void anoInteiro() {
        montarCenario();
        RelatorioDespesasDTO r = service.relatorio(ANO, null, null);

        assertEquals(RelatorioDespesaService.PERIODO_ANO, r.periodo());
        assertEquals(String.valueOf(ANO), r.descricao());
        assertEquals(7, r.quantidade());
        assertEquals("Juiz", r.despesas().get(0).nome());
        assertEquals("Uniforme", r.despesas().get(6).nome());
        assertEquals(new BigDecimal("2060.00"), r.total());
        assertEquals(somaListada(r), r.total());

        SubtotalTipoDespesaDTO taxas = r.subtotais().stream()
                .filter(s -> s.tipo() == TipoDespesa.TAXAS_SERVICOS).findFirst().orElseThrow();
        assertEquals(2, taxas.quantidade());
        assertEquals(new BigDecimal("115.00"), taxas.total());
        assertEquals(r.total(), somaSubtotais(r));
    }

    @Test
    @DisplayName("Geral: todas as despesas, de todos os anos")
    void geral() {
        RelatorioDespesasDTO antes = service.relatorio(null, null, null);
        montarCenario();
        RelatorioDespesasDTO r = service.relatorio(null, null, null);

        assertEquals(RelatorioDespesaService.PERIODO_GERAL, r.periodo());
        assertEquals("Geral", r.descricao());
        assertNull(r.ano());
        assertEquals(antes.quantidade() + 8, r.quantidade());
        assertEquals(new BigDecimal("2130.00"), r.total().subtract(antes.total()));
        assertEquals(somaListada(r), r.total(), "total = soma das despesas listadas");
        assertEquals(r.total(), somaSubtotais(r));
    }

    @Test
    @DisplayName("Validação: mês sem ano, mês fora de 1-12 e ano fora do intervalo")
    void validacao() {
        ValidacaoException semAno = assertThrows(ValidacaoException.class, () -> service.relatorio(null, 3, null));
        assertEquals(RelatorioDespesaService.MSG_MES_SEM_ANO, semAno.getErros().get("ano"));
        assertTrue(assertThrows(ValidacaoException.class, () -> service.relatorio(ANO, 13, null))
                .getErros().containsKey("mes"));
        assertTrue(assertThrows(ValidacaoException.class, () -> service.relatorio(1999, null, null))
                .getErros().containsKey("ano"));
    }

    @Test
    @DisplayName("Sufixo do arquivo: 2096-03, 2096 ou geral")
    void sufixoArquivo() {
        assertEquals(ANO + "-03", RelatorioDespesaService.sufixoArquivo(service.relatorio(ANO, 3, null)));
        assertEquals(String.valueOf(ANO), RelatorioDespesaService.sufixoArquivo(service.relatorio(ANO, null, null)));
        assertEquals("geral", RelatorioDespesaService.sufixoArquivo(service.relatorio(null, null, null)));
    }
}
