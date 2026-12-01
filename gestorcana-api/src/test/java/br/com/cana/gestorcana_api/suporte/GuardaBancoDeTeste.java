package br.com.cana.gestorcana_api.suporte;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.regex.Pattern;

/**
 * Trava de segurança dos testes: roda em TODO contexto Spring dos testes
 * (@SpringBootTest e @WebMvcTest), depois que os arquivos de configuração
 * foram lidos e antes de qualquer conexão com o banco.
 *
 * Se a URL do banco (datasource ou Flyway) não for o PostgreSQL local
 * "gestorcana_test", o teste é derrubado na hora. Assim, nenhum teste alcança
 * o Supabase de produção nem o gestorcana_restore, mesmo que alguém ative o
 * perfil "local", defina SPRING_DATASOURCE_URL ou importe o secrets.properties.
 *
 * Registrada em src/test/resources/META-INF/spring.factories (só existe nos testes).
 */
public class GuardaBancoDeTeste implements EnvironmentPostProcessor, Ordered {

    /** Único banco permitido nos testes. */
    private static final Pattern URL_PERMITIDA = Pattern.compile(
            "^jdbc:postgresql://(localhost|127\\.0\\.0\\.1)(:\\d+)?/gestorcana_test(\\?.*)?$");

    private static final String[] CHAVES = {"spring.datasource.url", "spring.flyway.url"};

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication app) {
        for (String chave : CHAVES) {
            String url;
            try {
                url = env.getProperty(chave);
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException("[GuardaBancoDeTeste] Não foi possível ler " + chave + ": " + e.getMessage(), e);
            }
            if (url == null || url.isBlank()) {
                if (chave.equals("spring.datasource.url")) {
                    throw new IllegalStateException("[GuardaBancoDeTeste] spring.datasource.url não definida. "
                            + "O src/test/resources/application.properties não foi carregado?");
                }
                continue; // sem URL própria, o Flyway usa a do datasource (já validada)
            }
            String limpa = url.trim();
            if (!URL_PERMITIDA.matcher(limpa).matches()) {
                throw new IllegalStateException("[GuardaBancoDeTeste] BLOQUEADO: os testes só podem usar o banco "
                        + "local gestorcana_test, mas " + chave + " aponta para " + semParametros(limpa) + ". "
                        + "Remova SPRING_PROFILES_ACTIVE / @ActiveProfiles(\"local\") / SPRING_DATASOURCE_URL "
                        + "ao rodar os testes.");
            }
        }
        System.out.println("[GuardaBancoDeTeste] OK: testes usam o banco "
                + semParametros(env.getProperty("spring.datasource.url")));
    }

    /** Mostra só host/porta/banco: nunca imprime parâmetros da URL (poderiam conter senha). */
    private static String semParametros(String url) {
        int i = url.indexOf('?');
        return i >= 0 ? url.substring(0, i) : url;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE; // depois da leitura dos .properties
    }
}
