package br.com.cana.service;

import br.com.cana.model.ReajusteMensalidade;
import com.google.gson.reflect.TypeToken;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Valor da mensalidade com vigência e reajuste, pela API (/mensalidade).
 *
 * GET /mensalidade/vigente é aberto (rótulo da tela de Contribuições). As vigências, a prévia
 * e o reajuste exigem a chave: sem ela, o ApiClient lança ApiClient.MENSAGEM_SEM_CHAVE.
 * Os outros erros chegam com a mensagem da API (texto simples).
 */
public class MensalidadeService {

    private MensalidadeService() {
    }

    /** O reajuste deixaria meses quitados por desconto e precisa da confirmação (409 da API). */
    public static class DescontosAConfirmarException extends Exception {
        private final transient ReajusteMensalidade.ConflitoDescontos conflito;

        DescontosAConfirmarException(ReajusteMensalidade.ConflitoDescontos conflito) {
            super(conflito.getMensagem());
            this.conflito = conflito;
        }

        public ReajusteMensalidade.ConflitoDescontos getConflito() {
            return conflito;
        }
    }

    /** GET /mensalidade/vigente?ano=&mes= ; null se não houver valor cadastrado (404). */
    public static ReajusteMensalidade.Vigente vigente(int ano, int mes) throws Exception {
        String json = ApiClient.getOuNulo("/mensalidade/vigente?ano=" + ano + "&mes=" + mes);
        return json == null ? null : ApiClient.GSON.fromJson(json, ReajusteMensalidade.Vigente.class);
    }

    /** GET /mensalidade/valores (com chave), da vigência mais antiga para a mais recente. */
    public static List<ReajusteMensalidade.Vigencia> valores() throws Exception {
        String json = ApiClient.getOuFalha("/mensalidade/valores");
        List<ReajusteMensalidade.Vigencia> lista = ApiClient.GSON.fromJson(json,
                new TypeToken<List<ReajusteMensalidade.Vigencia>>() {
                }.getType());
        return lista != null ? lista : List.of();
    }

    /** GET /mensalidade/reajuste/previa (com chave). Não grava nada. */
    public static ReajusteMensalidade.Previa previa(int ano, int mesInicio, BigDecimal valor) throws Exception {
        String json = ApiClient.getOuFalha("/mensalidade/reajuste/previa?ano=" + ano + "&mesInicio=" + mesInicio
                + "&valor=" + valor.toPlainString());
        return ApiClient.GSON.fromJson(json, ReajusteMensalidade.Previa.class);
    }

    /**
     * POST /mensalidade/reajuste (com chave). Sem confirmarDescontos e com meses que quitariam
     * por desconto, a API responde 409 em JSON: vira DescontosAConfirmarException.
     */
    public static ReajusteMensalidade.Previa reajustar(int ano, int mesInicio, BigDecimal valor,
                                                       boolean confirmarDescontos) throws Exception {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("ano", ano);
        corpo.put("mesInicio", mesInicio);
        corpo.put("valor", valor.toPlainString());
        corpo.put("confirmarDescontos", confirmarDescontos);
        try {
            String json = ApiClient.postOuFalha("/mensalidade/reajuste", ApiClient.GSON.toJson(corpo));
            return ApiClient.GSON.fromJson(json, ReajusteMensalidade.Previa.class);
        } catch (Exception ex) {
            String msg = ex.getMessage();
            if (msg != null && msg.trim().startsWith("{") && msg.contains("quitadosPorDesconto")) {
                throw new DescontosAConfirmarException(
                        ApiClient.GSON.fromJson(msg, ReajusteMensalidade.ConflitoDescontos.class));
            }
            throw ex;
        }
    }
}
