package br.com.cana.gestorcana_api.repository;

import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testa a tabela criada pela V3__despesa.sql no PostgreSQL de verdade (banco local gestorcana_test).
 * Se a migração ou o mapeamento da entidade estiverem errados, o contexto nem sobe (ddl-auto=validate).
 */
@SpringBootTest
@Transactional // Rollback automático
class DespesaRepositoryTest {

    // Ano sem dados reais, para a consulta depender só do que o teste grava
    private static final int ANO = 2099;

    @Autowired
    private DespesaRepository repository;
    @Autowired
    private JdbcTemplate jdbc;

    private Despesa despesa(String nome, LocalDate data) {
        Despesa d = new Despesa();
        d.setNome(nome);
        d.setData(data);
        d.setTipo(TipoDespesa.MATERIAL_ESPORTIVO);
        d.setQuantidade(3);
        d.setValorUnitario(new BigDecimal("120.00"));
        return repository.saveAndFlush(d);
    }

    @Test
    @DisplayName("Grava com id gerado pelo banco e preenche criado_em / atualizado_em (RNF15)")
    void gravaComDatasDeControle() {
        Despesa d = despesa("Bolas", LocalDate.of(ANO, 3, 10));
        assertNotNull(d.getId());
        assertNotNull(d.getCriadoEm());
        assertNotNull(d.getAtualizadoEm());
        assertEquals(new BigDecimal("360.00"), d.calcularTotal());
    }

    @Test
    @DisplayName("Período: só as do intervalo, da mais recente para a mais antiga")
    void periodoOrdenado() {
        despesa("Fevereiro", LocalDate.of(ANO, 2, 28));
        Despesa d1 = despesa("Começo de março", LocalDate.of(ANO, 3, 1));
        Despesa d2 = despesa("Fim de março", LocalDate.of(ANO, 3, 31));
        despesa("Abril", LocalDate.of(ANO, 4, 1));

        List<Despesa> marco = repository.findByDataBetweenOrderByDataDescIdDesc(
                LocalDate.of(ANO, 3, 1), LocalDate.of(ANO, 3, 31));

        assertEquals(List.of(d2.getId(), d1.getId()), marco.stream().map(Despesa::getId).toList());
    }

    // Um teste por CHECK: no PostgreSQL, depois de um erro a transação fica abortada.
    private static final String INSERT_DIRETO =
            "INSERT INTO despesa (nome, data, tipo, quantidade, valor_unitario) VALUES ('X', DATE '2099-01-01', ?, ?, ?)";

    @Test
    @DisplayName("CHECK da V3: quantidade 0 é recusada pelo banco, mesmo por SQL direto")
    void checkQuantidade() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(INSERT_DIRETO, "UNIFORMES", 0, new BigDecimal("1.00")));
    }

    @Test
    @DisplayName("CHECK da V3: valor unitário 0 é recusado pelo banco")
    void checkValor() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(INSERT_DIRETO, "UNIFORMES", 1, new BigDecimal("0.00")));
    }

    @Test
    @DisplayName("CHECK da V3: tipo fora do enum é recusado pelo banco")
    void checkTipo() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(INSERT_DIRETO, "BOLAS", 1, new BigDecimal("1.00")));
    }

    @Test
    @DisplayName("V3: insert direto com os campos mínimos preenche criado_em e atualizado_em (DEFAULT now())")
    void defaultsDoBanco() {
        jdbc.update(INSERT_DIRETO, "UNIFORMES", 1, new BigDecimal("1.00"));
        Integer semData = jdbc.queryForObject(
                "SELECT count(*) FROM despesa WHERE nome = 'X' AND (criado_em IS NULL OR atualizado_em IS NULL)",
                Integer.class);
        assertEquals(0, semData);
    }
}
