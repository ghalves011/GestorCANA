package br.com.cana.gestorcana_api.exception;

import br.com.cana.gestorcana_api.dto.PreviaReajusteDTO;

import java.util.List;

/**
 * O reajuste deixaria meses quitados por desconto e não veio confirmarDescontos = true.
 * O controller responde 409 em JSON com a mensagem e a lista; nada é gravado.
 */
public class DescontosAConfirmarException extends RuntimeException {

    private final List<PreviaReajusteDTO.QuitadoPorDesconto> quitadosPorDesconto;

    public DescontosAConfirmarException(String mensagem, List<PreviaReajusteDTO.QuitadoPorDesconto> quitados) {
        super(mensagem);
        this.quitadosPorDesconto = List.copyOf(quitados);
    }

    public List<PreviaReajusteDTO.QuitadoPorDesconto> getQuitadosPorDesconto() {
        return quitadosPorDesconto;
    }
}
