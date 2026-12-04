-- V5: liga o Row Level Security (RLS) em todas as tabelas do schema public
-- (alerta do Supabase "rls_disabled_in_public").
--
-- ============================================================================
-- REGRA A PARTIR DE AGORA: toda tabela nova criada numa migração já deve vir com
--     ALTER TABLE public.<tabela> ENABLE ROW LEVEL SECURITY;
-- logo depois do CREATE TABLE, na mesma migração.
-- ============================================================================
--
-- Por que assim:
--   - SEM políticas (CREATE POLICY): os papéis "anon" e "authenticated" do Supabase
--     (a API REST pública do Supabase) ficam sem acesso nenhum às linhas.
--   - SEM "FORCE ROW LEVEL SECURITY": o dono das tabelas (postgres), que é o usuário
--     da API, continua lendo e gravando normalmente, porque o RLS não se aplica ao dono.
--   - ENABLE em tabela que já tem RLS ligado não faz nada, então esta migração roda igual
--     no Supabase, no gestorcana_restore e no gestorcana_test.
--
-- A flyway_schema_history NÃO é alterada aqui: durante a migração, o próprio Flyway mantém
-- outra conexão lendo essa tabela, e o ALTER TABLE dela ficaria esperando para sempre.
-- O RLS dela é ligado no callback afterMigrate.sql (nesta mesma pasta), que roda depois
-- que o Flyway solta essa tabela.
--
-- O laço pega todas as tabelas comuns e particionadas do schema public que existirem no
-- momento (inclusive alguma criada fora das migrações), sem depender de uma lista fixa.

DO $$
DECLARE
    t record;
BEGIN
    FOR t IN
        SELECT c.relname
          FROM pg_class c
          JOIN pg_namespace n ON n.oid = c.relnamespace
         WHERE n.nspname = 'public'
           AND c.relkind IN ('r', 'p')
           AND c.relname <> 'flyway_schema_history'
    LOOP
        EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', t.relname);
    END LOOP;
END
$$;
