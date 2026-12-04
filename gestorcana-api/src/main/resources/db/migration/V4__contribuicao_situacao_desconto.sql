-- V4: situação da contribuição (RF28, RN19, RN20) e desconto (RN21)
--
-- situacao    : PENDENTE, PAGO ou DM (Dispensa de Mensalidade). É a fonte da verdade.
-- desconto    : valor abatido da mensalidade (0 = sem desconto).
-- mensalidade : valor cheio do mês, guardado à parte porque "valor" passa a ser
--               consequência da situação (PAGO = mensalidade - desconto, DM = 0) e,
--               sem esta coluna, não daria para voltar um mês para PENDENTE.
--
-- A coluna "pago" continua existindo e SINCRONIZADA (PAGO e DM = 1, PENDENTE = 0)
-- enquanto houver clientes antigos; será removida num cartão futuro.

ALTER TABLE public.contribuicao
    ADD COLUMN situacao    varchar(10),
    ADD COLUMN desconto    numeric(10,2) NOT NULL DEFAULT 0,
    ADD COLUMN mensalidade numeric(10,2);

-- Conversão dos dados atuais:
--   pago = 1 e valor > 0 -> PAGO
--   pago = 1 e valor = 0 -> DM   (valor nulo conta como 0)
--   pago = 0 (ou nulo)   -> PENDENTE
UPDATE public.contribuicao
   SET situacao = CASE
           WHEN pago = 1 AND COALESCE(valor, 0) > 0 THEN 'PAGO'
           WHEN pago = 1                            THEN 'DM'
           ELSE 'PENDENTE'
       END;

-- Mensalidade cheia: o próprio valor gravado. Só no D.M (valor 0) o valor original
-- se perdeu; ali vale R$ 50,00, o valor padrão usado desde sempre pelos clientes.
-- O valor nulo de um mês PENDENTE também passa a ser a mensalidade (PENDENTE não entra no saldo).
UPDATE public.contribuicao
   SET mensalidade = CASE WHEN COALESCE(valor, 0) > 0 THEN valor ELSE 50.00 END,
       pago        = CASE WHEN situacao = 'PENDENTE' THEN 0 ELSE 1 END,
       valor       = CASE WHEN situacao = 'DM' THEN 0
                          WHEN situacao = 'PENDENTE' AND valor IS NULL THEN 50.00
                          ELSE valor END;

ALTER TABLE public.contribuicao
    ALTER COLUMN situacao    SET NOT NULL,
    ALTER COLUMN situacao    SET DEFAULT 'PENDENTE',
    ALTER COLUMN mensalidade SET NOT NULL,
    ALTER COLUMN pago        SET NOT NULL;

-- Mesmos valores do enum SituacaoContribuicao
ALTER TABLE public.contribuicao
    ADD CONSTRAINT ck_contribuicao_situacao CHECK (situacao IN ('PENDENTE', 'PAGO', 'DM'));

-- "pago" sempre espelha a situação
ALTER TABLE public.contribuicao
    ADD CONSTRAINT ck_contribuicao_pago_sincronizado CHECK (
        (situacao = 'PENDENTE' AND pago = 0) OR (situacao IN ('PAGO', 'DM') AND pago = 1));

-- RN21: 0 <= desconto <= mensalidade
ALTER TABLE public.contribuicao
    ADD CONSTRAINT ck_contribuicao_desconto CHECK (desconto >= 0 AND desconto <= mensalidade);

ALTER TABLE public.contribuicao
    ADD CONSTRAINT ck_contribuicao_mensalidade CHECK (mensalidade > 0);

-- RN19: mês em D.M vale R$ 0,00
ALTER TABLE public.contribuicao
    ADD CONSTRAINT ck_contribuicao_dm_sem_valor CHECK (situacao <> 'DM' OR valor = 0);

-- Um único registro por jogador/mês/ano; também atende a busca por ano (findByAno)
CREATE UNIQUE INDEX ux_contribuicao_ano_mes_jogador
    ON public.contribuicao (ano, mes, jogador_id);
