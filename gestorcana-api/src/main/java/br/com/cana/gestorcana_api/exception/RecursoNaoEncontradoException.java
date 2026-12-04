package br.com.cana.gestorcana_api.exception;

/**
 * O registro pedido não existe (o controller responde 404).
 * A mensagem é pensada para ser mostrada ao usuário.
 */
public class RecursoNaoEncontradoException extends RuntimeException {

    public RecursoNaoEncontradoException(String mensagem) {
        super(mensagem);
    }
}
