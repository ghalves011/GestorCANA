package br.com.cana.gestorcana_api.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * V5 (RLS) rodando no gestorcana_test: o contexto só sobe se o Flyway aplicou a migração,
 * e as outras classes de teste já provam que a API (dona das tabelas) continua lendo e gravando.
 */
@SpringBootTest
class MigracaoV5RlsTest {

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("V5 + afterMigrate: todas as tabelas do public com RLS ligado (inclusive flyway_schema_history), sem FORCE e sem políticas")
    void rlsEmTodasAsTabelas() throws Exception {
        try (Connection con = dataSource.getConnection(); Statement st = con.createStatement()) {
            List<String> semRls = new ArrayList<>();
            List<String> comForce = new ArrayList<>();
            List<String> tabelas = new ArrayList<>();
            try (ResultSet rs = st.executeQuery("""
                    SELECT c.relname, c.relrowsecurity, c.relforcerowsecurity
                      FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                     WHERE n.nspname = 'public' AND c.relkind IN ('r', 'p')
                    """)) {
                while (rs.next()) {
                    tabelas.add(rs.getString(1));
                    if (!rs.getBoolean(2)) {
                        semRls.add(rs.getString(1));
                    }
                    if (rs.getBoolean(3)) {
                        comForce.add(rs.getString(1));
                    }
                }
            }
            assertTrue(tabelas.containsAll(List.of("flyway_schema_history", "jogador", "contribuicao", "despesa",
                    "temporada", "partida", "jogadorpartida", "evento", "endereco")), "tabelas: " + tabelas);
            assertEquals(List.of(), semRls, "tabelas sem RLS");
            assertEquals(List.of(), comForce, "tabelas com FORCE ROW LEVEL SECURITY");

            try (ResultSet rs = st.executeQuery("""
                    SELECT count(*) FROM pg_policy p
                      JOIN pg_class c ON c.oid = p.polrelid
                      JOIN pg_namespace n ON n.oid = c.relnamespace
                     WHERE n.nspname = 'public'
                    """)) {
                rs.next();
                assertEquals(0, rs.getInt(1), "não deve haver políticas: anon/authenticated ficam sem acesso");
            }

            try (ResultSet rs = st.executeQuery(
                    "SELECT success FROM flyway_schema_history WHERE version = '5'")) {
                assertTrue(rs.next(), "V5 não aparece no histórico do Flyway");
                assertTrue(rs.getBoolean(1));
            }
        }
    }

    @Test
    @DisplayName("Papel sem ser dono (como o anon do Supabase) não vê nenhuma linha; o dono vê")
    void papelSemPoliticaNaoVeNada() throws Exception {
        try (Connection con = dataSource.getConnection()) {
            con.setAutoCommit(false);
            try (Statement st = con.createStatement()) {
                // Tudo dentro da transação, desfeito no final (o papel também: CREATE ROLE é transacional)
                st.execute("INSERT INTO public.jogador (nome, posicao) VALUES ('Teste RLS', 'Meia')");
                st.execute("CREATE ROLE teste_rls_sem_acesso NOLOGIN");
                st.execute("GRANT USAGE ON SCHEMA public TO teste_rls_sem_acesso");
                st.execute("GRANT SELECT ON public.jogador TO teste_rls_sem_acesso");

                try (ResultSet rs = st.executeQuery("SELECT count(*) FROM public.jogador")) {
                    rs.next();
                    assertTrue(rs.getLong(1) > 0, "o dono (usuário da API) deve continuar vendo as linhas");
                }

                st.execute("SET LOCAL ROLE teste_rls_sem_acesso");
                try (ResultSet rs = st.executeQuery("SELECT count(*) FROM public.jogador")) {
                    rs.next();
                    assertEquals(0, rs.getLong(1), "sem política, o RLS esconde todas as linhas");
                }
            } finally {
                con.rollback();
                con.setAutoCommit(true);
            }
        }
    }
}
