package br.com.cana.gestorcana_api.util;

import br.com.cana.gestorcana_api.entity.Jogador;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Quando a cobrança de um jogador começa: a regra num lugar só.
 *
 *   inicioCobranca = max(dataAdmissao, inicioControleFinanceiro)
 *
 * O início do controle financeiro vem da configuração gestorcana.inicio-cobranca (2026-01-01).
 * Antes dele não existe dívida de ninguém, mesmo que a admissão real seja mais antiga: assim o
 * cadastro pode guardar a data verdadeira (ex.: 2015) sem cobrar os anos em que o sistema não
 * existia. Admissão nula vale o início do controle.
 *
 * A regra é por mês: o dia não importa (quem entrou em 25/08 já deve agosto). Um mês só pode ser
 * cobrado, contado ou considerado dívida se (ano, mes) >= (ano, mês) do inicioCobranca.
 *
 * Os lotes antigos foram gerados de janeiro a dezembro para todos, antes da regra da admissão.
 * Por isso existem linhas PENDENTE de meses anteriores ao início: elas continuam no banco, só não
 * contam. Editar a admissão nunca cria nem apaga contribuições.
 *
 * É só a parte do início. Para ser dívida vencida o mês ainda precisa estar PENDENTE com valor
 * devido maior que zero (Contribuicao.isDivida), já ter vencido (VencimentoUtil) e ser de um
 * jogador ativo e não isento (RegraJogador).
 *
 * Use primeiroMes/cobravel no código e CONDICAO_SQL (com o parâmetro :inicioCobranca =
 * inicioCobrancaEmMeses()) nas consultas: não repita a condição nem use a admissão direto.
 */
@Component
public class RegraCobranca {

    public static final String PROPRIEDADE = "gestorcana.inicio-cobranca";

    /**
     * A mesma regra para as consultas, JPQL ou SQL nativo. Exige os apelidos "c" (contribuicao)
     * e "j" (jogador) e o parâmetro :inicioCobranca (inicioCobrancaEmMeses()). Em SQL nativo,
     * dataAdmissao vira a coluna dataadmissao (o PostgreSQL não diferencia maiúsculas em nomes
     * sem aspas).
     */
    public static final String CONDICAO_SQL = "((c.ano * 12 + c.mes) >= :inicioCobranca "
            + "AND (j.dataAdmissao IS NULL OR (c.ano * 12 + c.mes) >= "
            + "(EXTRACT(YEAR FROM j.dataAdmissao) * 12 + EXTRACT(MONTH FROM j.dataAdmissao))))";

    private final LocalDate inicioControleFinanceiro;

    /**
     * Sem a configuração, ou com uma data inválida, a aplicação não sobe: cobrar a partir de uma
     * data errada é pior do que não subir.
     */
    public RegraCobranca(@Value("${" + PROPRIEDADE + ":}") String inicioControleFinanceiro) {
        this.inicioControleFinanceiro = ler(inicioControleFinanceiro);
    }

    private static LocalDate ler(String valor) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException("Configuração ausente: " + PROPRIEDADE
                    + ". Informe o início do controle financeiro no application.properties, no formato "
                    + "aaaa-mm-dd (ex.: " + PROPRIEDADE + "=2026-01-01).");
        }
        try {
            return LocalDate.parse(valor.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalStateException("Configuração inválida: " + PROPRIEDADE + "=" + valor.trim()
                    + ". Use uma data no formato aaaa-mm-dd (ex.: 2026-01-01).", e);
        }
    }

    /** O início do controle financeiro (a configuração), antes de qualquer dívida. */
    public LocalDate inicioControleFinanceiro() {
        return inicioControleFinanceiro;
    }

    /** max(admissão, início do controle financeiro); admissão nula vale o início. */
    public LocalDate inicioCobranca(LocalDate admissao) {
        return (admissao == null || admissao.isBefore(inicioControleFinanceiro)) ? inicioControleFinanceiro : admissao;
    }

    public LocalDate inicioCobranca(Jogador jogador) {
        return inicioCobranca(jogador != null ? jogador.getDataAdmissao() : null);
    }

    /** O valor do parâmetro :inicioCobranca das consultas (ano * 12 + mês do início do controle). */
    public int inicioCobrancaEmMeses() {
        return inicioControleFinanceiro.getYear() * 12 + inicioControleFinanceiro.getMonthValue();
    }

    /**
     * Primeiro mês cobrável do ano para quem tem esta admissão: início da cobrança em ano anterior
     * = 1; no próprio ano = o mês dele; em ano futuro = 13, ou seja, nenhum mês do ano.
     */
    public int primeiroMes(int ano, LocalDate admissao) {
        LocalDate inicio = inicioCobranca(admissao);
        if (inicio.getYear() < ano) {
            return 1;
        }
        return inicio.getYear() > ano ? 13 : inicio.getMonthValue();
    }

    public int primeiroMes(int ano, Jogador jogador) {
        return primeiroMes(ano, jogador != null ? jogador.getDataAdmissao() : null);
    }

    public boolean cobravel(int ano, int mes, LocalDate admissao) {
        return mes >= primeiroMes(ano, admissao);
    }

    /** O ano inteiro é anterior ao início do controle financeiro: ninguém é cobrado nele. */
    public boolean anoAntesDoInicio(int ano) {
        return ano < inicioControleFinanceiro.getYear();
    }
}
