package br.com.cana.gestorcana_api.util;

import br.com.cana.gestorcana_api.entity.Jogador;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/** inicioCobranca = max(admissão, gestorcana.inicio-cobranca). Sem banco. */
class RegraCobrancaTest {

    private final RegraCobranca regra = new RegraCobranca("2026-01-01");

    private static Jogador admitido(LocalDate admissao) {
        Jogador j = new Jogador();
        j.setDataAdmissao(admissao);
        return j;
    }

    @Test
    @DisplayName("inicioCobranca: 2015 vira 2026-01; 06/2026 fica 06/2026; 01/01/2026 fica; nula vale o início")
    void inicioCobranca() {
        assertEquals(LocalDate.of(2026, 1, 1), regra.inicioCobranca(admitido(LocalDate.of(2015, 3, 10))));
        assertEquals(LocalDate.of(2026, 6, 15), regra.inicioCobranca(admitido(LocalDate.of(2026, 6, 15))));
        assertEquals(LocalDate.of(2026, 1, 1), regra.inicioCobranca(admitido(LocalDate.of(2026, 1, 1))));
        assertEquals(LocalDate.of(2026, 1, 1), regra.inicioCobranca(admitido(null)));
        assertEquals(LocalDate.of(2026, 1, 1), regra.inicioCobranca((Jogador) null));
        assertEquals(LocalDate.of(2026, 1, 1), regra.inicioControleFinanceiro());
    }

    @Test
    @DisplayName("primeiroMes: admissão antiga não cobra antes de 2026; a partir de 2026 é igual à regra da admissão")
    void primeiroMes() {
        LocalDate de2015 = LocalDate.of(2015, 3, 10);
        assertEquals(13, regra.primeiroMes(2025, de2015), "2025: nenhum mês");
        assertEquals(13, regra.primeiroMes(2015, de2015), "nem o ano da admissão real");
        assertEquals(1, regra.primeiroMes(2026, de2015));
        assertEquals(1, regra.primeiroMes(2027, de2015));

        assertEquals(13, regra.primeiroMes(2025, (LocalDate) null), "nula: nada antes do início");
        assertEquals(1, regra.primeiroMes(2026, (LocalDate) null));

        // Admissões a partir de 2026: o mesmo de antes (mês da admissão no ano dela)
        LocalDate junho = LocalDate.of(2026, 6, 15);
        assertEquals(13, regra.primeiroMes(2025, junho));
        assertEquals(6, regra.primeiroMes(2026, junho));
        assertEquals(1, regra.primeiroMes(2027, junho));
        assertEquals(1, regra.primeiroMes(2026, LocalDate.of(2026, 1, 1)));
        assertEquals(13, regra.primeiroMes(2026, LocalDate.of(2027, 2, 1)));

        assertFalse(regra.cobravel(2025, 12, de2015));
        assertTrue(regra.cobravel(2026, 1, de2015));
        assertFalse(regra.cobravel(2026, 5, junho));
        assertTrue(regra.cobravel(2026, 6, junho));
    }

    @Test
    @DisplayName("Parâmetro das consultas e ano anterior ao início")
    void parametroDasConsultas() {
        assertEquals(2026 * 12 + 1, regra.inicioCobrancaEmMeses());
        assertTrue(regra.anoAntesDoInicio(2025));
        assertFalse(regra.anoAntesDoInicio(2026));
        // O dia da configuração não importa: a regra é por mês
        assertEquals(2026 * 12 + 3, new RegraCobranca("2026-03-20").inicioCobrancaEmMeses());
    }

    @Test
    @DisplayName("Configuração ausente ou inválida: erro com mensagem clara")
    void configuracaoAusenteOuInvalida() {
        IllegalStateException ausente = assertThrows(IllegalStateException.class, () -> new RegraCobranca(""));
        assertTrue(ausente.getMessage().startsWith("Configuração ausente: gestorcana.inicio-cobranca"), ausente.getMessage());
        assertThrows(IllegalStateException.class, () -> new RegraCobranca(null));
        assertThrows(IllegalStateException.class, () -> new RegraCobranca("   "));

        IllegalStateException invalida = assertThrows(IllegalStateException.class, () -> new RegraCobranca("01/01/2026"));
        assertTrue(invalida.getMessage().startsWith("Configuração inválida: gestorcana.inicio-cobranca=01/01/2026"),
                invalida.getMessage());
        assertThrows(IllegalStateException.class, () -> new RegraCobranca("2026-13-01"));
    }

    @Test
    @DisplayName("A aplicação não sobe sem a configuração (ou com ela inválida) e sobe com ela")
    void contextoSpring() {
        ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(RegraCobranca.class);

        runner.run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).rootCause()
                    .hasMessageStartingWith("Configuração ausente: gestorcana.inicio-cobranca");
        });
        runner.withPropertyValues("gestorcana.inicio-cobranca=2026/01/01").run(ctx -> {
            assertThat(ctx).hasFailed();
            // A causa raiz é a DateTimeParseException; a mensagem clara vem logo acima dela
            assertThat(ctx.getStartupFailure())
                    .hasStackTraceContaining("Configuração inválida: gestorcana.inicio-cobranca=2026/01/01. "
                            + "Use uma data no formato aaaa-mm-dd");
        });
        runner.withPropertyValues("gestorcana.inicio-cobranca=2026-01-01").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertEquals(LocalDate.of(2026, 1, 1), ctx.getBean(RegraCobranca.class).inicioControleFinanceiro());
        });
    }
}
