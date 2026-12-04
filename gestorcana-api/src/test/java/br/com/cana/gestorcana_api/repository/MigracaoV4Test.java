package br.com.cana.gestorcana_api.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Conversão dos dados da V4 (RF28), rodando o script de verdade no gestorcana_test.
 *
 * Tudo acontece numa única transação que é desfeita no final (o PostgreSQL desfaz
 * DDL também): a tabela volta ao formato da V3, recebe dados de exemplo, a V4 roda
 * em cima deles e o resultado é conferido. Nada fica gravado.
 */
@SpringBootTest
class MigracaoV4Test {

    private static final String SCRIPT_V4 = "db/migration/V4__contribuicao_situacao_desconto.sql";
    private static final int ANO = 2098;

    // Desfaz a V4, deixando a tabela como estava na V3
    private static final String VOLTAR_PARA_V3 = """
            DROP INDEX public.ux_contribuicao_ano_mes_jogador;
            ALTER TABLE public.contribuicao
                DROP CONSTRAINT ck_contribuicao_situacao,
                DROP CONSTRAINT ck_contribuicao_pago_sincronizado,
                DROP CONSTRAINT ck_contribuicao_desconto,
                DROP CONSTRAINT ck_contribuicao_mensalidade,
                DROP CONSTRAINT ck_contribuicao_dm_sem_valor,
                DROP COLUMN situacao,
                DROP COLUMN desconto,
                DROP COLUMN mensalidade,
                ALTER COLUMN pago DROP NOT NULL;
            """;

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("V4: pago=1/valor>0 -> PAGO, pago=1/valor=0 -> DM, pago=0 -> PENDENTE, com pago sincronizado")
    void conversao() throws Exception {
        try (Connection con = dataSource.getConnection()) {
            con.setAutoCommit(false);
            try {
                executar(con, VOLTAR_PARA_V3);

                int jogadorId = inserirJogador(con);
                // mes -> {pago, valor}; null = coluna nula
                Object[][] exemplos = {
                        {1, 1, "50.00"},   // PAGO
                        {2, 1, "35.00"},   // PAGO (valor diferente de 50)
                        {3, 1, "0.00"},    // DM
                        {4, 1, null},      // DM (valor nulo conta como 0)
                        {5, 0, "50.00"},   // PENDENTE
                        {6, 0, "0.00"},    // PENDENTE
                        {7, null, "50.00"}, // PENDENTE (pago nulo)
                        {8, 0, null},      // PENDENTE (valor nulo)
                };
                for (Object[] e : exemplos) {
                    inserirV3(con, jogadorId, (Integer) e[0], (Integer) e[1], (String) e[2]);
                }

                executar(con, new String(new ClassPathResource(SCRIPT_V4).getInputStream().readAllBytes(),
                        StandardCharsets.UTF_8));

                Map<Integer, Object[]> lido = ler(con, jogadorId);
                conferir(lido.get(1), "PAGO", 1, "50.00", "50.00");
                conferir(lido.get(2), "PAGO", 1, "35.00", "35.00");
                conferir(lido.get(3), "DM", 1, "0.00", "50.00");
                conferir(lido.get(4), "DM", 1, "0.00", "50.00");
                conferir(lido.get(5), "PENDENTE", 0, "50.00", "50.00");
                conferir(lido.get(6), "PENDENTE", 0, "0.00", "50.00");
                conferir(lido.get(7), "PENDENTE", 0, "50.00", "50.00");
                conferir(lido.get(8), "PENDENTE", 0, "50.00", "50.00");
                for (Object[] l : lido.values()) {
                    assertEquals(0, new BigDecimal("0").compareTo((BigDecimal) l[4]), "desconto começa em 0");
                }

                // Os CHECKs passam a valer depois da conversão
                assertRecusa(con, "UPDATE public.contribuicao SET pago = 0 WHERE jogador_id = " + jogadorId
                        + " AND mes = 1");
                assertRecusa(con, "UPDATE public.contribuicao SET desconto = 50.01 WHERE jogador_id = " + jogadorId
                        + " AND mes = 5");
                assertRecusa(con, "UPDATE public.contribuicao SET valor = 10 WHERE jogador_id = " + jogadorId
                        + " AND mes = 3");
                assertRecusa(con, "UPDATE public.contribuicao SET situacao = 'OUTRA' WHERE jogador_id = " + jogadorId
                        + " AND mes = 5");
                assertRecusa(con, "INSERT INTO public.contribuicao (jogador_id, mes, ano, pago, valor, mensalidade) "
                        + "VALUES (" + jogadorId + ", 5, " + ANO + ", 0, 50, 50)"); // duplicado
            } finally {
                con.rollback();
            }
        }
    }

    private static void executar(Connection con, String sql) throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute(sql);
        }
    }

    private static int inserirJogador(Connection con) throws SQLException {
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("INSERT INTO public.jogador (nome) VALUES ('Teste Migração V4') RETURNING id")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void inserirV3(Connection con, int jogadorId, int mes, Integer pago, String valor) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "INSERT INTO public.contribuicao (jogador_id, mes, ano, pago, valor) VALUES (?, ?, ?, ?, ?)")) {
            ps.setInt(1, jogadorId);
            ps.setInt(2, mes);
            ps.setInt(3, ANO);
            ps.setObject(4, pago);
            ps.setBigDecimal(5, valor == null ? null : new BigDecimal(valor));
            ps.executeUpdate();
        }
    }

    /** mes -> {situacao, pago, valor, mensalidade, desconto} */
    private static Map<Integer, Object[]> ler(Connection con, int jogadorId) throws SQLException {
        Map<Integer, Object[]> mapa = new HashMap<>();
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT mes, situacao, pago, valor, mensalidade, desconto FROM public.contribuicao WHERE jogador_id = ?")) {
            ps.setInt(1, jogadorId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    mapa.put(rs.getInt(1), new Object[] {
                            rs.getString(2), rs.getInt(3), rs.getBigDecimal(4), rs.getBigDecimal(5), rs.getBigDecimal(6)});
                }
            }
        }
        assertEquals(8, mapa.size());
        return mapa;
    }

    private static void conferir(Object[] l, String situacao, int pago, String valor, String mensalidade) {
        assertEquals(situacao, l[0]);
        assertEquals(pago, l[1], "pago sincronizado com " + situacao);
        assertEquals(0, new BigDecimal(valor).compareTo((BigDecimal) l[2]), "valor de " + situacao);
        assertEquals(0, new BigDecimal(mensalidade).compareTo((BigDecimal) l[3]), "mensalidade de " + situacao);
    }

    /** O comando tem que ser recusado pelo banco; o savepoint mantém a transação utilizável. */
    private static void assertRecusa(Connection con, String sql) throws SQLException {
        Savepoint sp = con.setSavepoint();
        try {
            executar(con, sql);
            fail("O banco deveria recusar: " + sql);
        } catch (SQLException esperado) {
            con.rollback(sp);
        }
    }
}
