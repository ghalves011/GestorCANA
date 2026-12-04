-- Callback do Flyway (não é uma migração versionada): roda ao fim de todo "migrate",
-- depois que o Flyway solta a tabela de histórico.
--
-- Liga o RLS na flyway_schema_history (complemento da V5__habilitar_rls.sql; lá não dá,
-- porque o Flyway mantém essa tabela em uso durante a migração e o ALTER TABLE travaria).
-- Sem políticas e sem FORCE, como as demais tabelas: anon/authenticated sem acesso e o
-- dono (postgres, usuário da API) com acesso normal.
--
-- Só altera se o RLS ainda estiver desligado: nas subidas seguintes não pega lock nenhum.
-- Se a tabela tiver outro nome (spring.flyway.table), não faz nada.

DO $$
BEGIN
    IF EXISTS (SELECT 1
                 FROM pg_class c
                 JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'public'
                  AND c.relname = 'flyway_schema_history'
                  AND NOT c.relrowsecurity) THEN
        ALTER TABLE public.flyway_schema_history ENABLE ROW LEVEL SECURITY;
    END IF;
END
$$;
