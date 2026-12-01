package br.com.cana.gestorcana_api.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Erro de validação feito no service (regras que o Bean Validation não cobre),
 * com a mensagem de cada campo. O controller devolve 400 com { "erros": { campo: mensagem } }.
 */
public class ValidacaoException extends RuntimeException {

    private final Map<String, String> erros;

    public ValidacaoException(Map<String, String> erros) {
        super(String.join(" ", erros.values()));
        this.erros = Collections.unmodifiableMap(new LinkedHashMap<>(erros));
    }

    public Map<String, String> getErros() {
        return erros;
    }
}
