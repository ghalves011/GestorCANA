package br.com.cana.gestorcana_api.suporte;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.platform.commons.support.AnnotationSupport;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Extensão JUnit global (ativada por src/test/resources/junit-platform.properties
 * e META-INF/services). Para toda classe com @SpringBootTest, que sobe o contexto
 * completo e portanto precisa de banco, exige a variável TEST_DB_PASSWORD e falha
 * com uma mensagem clara se ela não estiver configurada.
 *
 * Testes de unidade (Mockito) e @WebMvcTest não são afetados: não usam banco.
 */
public class ExigeBancoDeTesteExtension implements BeforeAllCallback {

    static final String VARIAVEL = "TEST_DB_PASSWORD";

    @Override
    public void beforeAll(ExtensionContext context) {
        boolean precisaDeBanco = context.getTestClass()
                .map(c -> AnnotationSupport.isAnnotated(c, SpringBootTest.class))
                .orElse(false);
        if (!precisaDeBanco) {
            return;
        }
        String senha = System.getProperty(VARIAVEL, System.getenv(VARIAVEL));
        if (senha == null || senha.isBlank()) {
            throw new IllegalStateException("Banco de teste não configurado: configure " + VARIAVEL
                    + " e crie o banco gestorcana_test "
                    + "(createdb -h localhost -U postgres -E UTF8 -T template0 gestorcana_test).");
        }
    }
}
