-- ---------------------------------------------------------------------
-- RF06: remove 6 campos do cadastro do jogador
--   pé dominante, altura, peso, time anterior, tempo de experiência
--   e grau de relação com o padrinho (o padrinho_id continua).
-- Novo campo: contato de emergência (texto livre e opcional, até 60
-- caracteres), ao lado do telefone de emergência.
--
-- O RLS da tabela jogador já está ativo desde a V5: nada a fazer aqui.
-- ---------------------------------------------------------------------

ALTER TABLE public.jogador DROP COLUMN IF EXISTS pedominante;
ALTER TABLE public.jogador DROP COLUMN IF EXISTS altura;
ALTER TABLE public.jogador DROP COLUMN IF EXISTS peso;
ALTER TABLE public.jogador DROP COLUMN IF EXISTS timeanterior;
ALTER TABLE public.jogador DROP COLUMN IF EXISTS tempoexperiencia;
ALTER TABLE public.jogador DROP COLUMN IF EXISTS graurelacaopadrinho;

ALTER TABLE public.jogador ADD COLUMN IF NOT EXISTS contatoemergencia character varying(60) NULL;
