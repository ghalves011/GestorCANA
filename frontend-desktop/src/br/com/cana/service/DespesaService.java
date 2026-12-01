package br.com.cana.service;

import java.lang.reflect.Type;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import br.com.cana.model.Despesa;
import br.com.cana.model.TipoDespesa;
import br.com.cana.util.MoedaUtil;

/**
 * Ponto central para as despesas vindas da API (RF13-RF16).
 * POST e PUT exigem a chave de acesso, como o DELETE; o ApiClient já envia o cabeçalho.
 */
public class DespesaService {

    private DespesaService() {
    }

    /** GET /despesas/tipos: valores e rótulos para montar o combo. */
    public static List<TipoDespesa> listarTipos() throws Exception {
        String json = ApiClient.getOuFalha("/despesas/tipos");
        Type tipo = new TypeToken<List<TipoDespesa>>() {
        }.getType();
        List<TipoDespesa> lista = ApiClient.GSON.fromJson(json, tipo);
        return lista != null ? lista : new ArrayList<>();
    }

    /** GET /despesas?inicio=&fim= (da mais recente para a mais antiga, cada uma já com o total). */
    public static List<Despesa> listar(LocalDate inicio, LocalDate fim) throws Exception {
        String json = ApiClient.getOuFalha("/despesas?inicio=" + inicio + "&fim=" + fim);
        Type tipo = new TypeToken<List<Despesa>>() {
        }.getType();
        List<Despesa> lista = ApiClient.GSON.fromJson(json, tipo);
        return lista != null ? lista : new ArrayList<>();
    }

    /** GET /despesas/{id}. Devolve null se ela não existir mais (404). */
    public static Despesa buscar(int id) throws Exception {
        String json = ApiClient.getOuNulo("/despesas/" + id);
        if (json == null || json.isBlank()) {
            return null;
        }
        return ApiClient.GSON.fromJson(json, Despesa.class);
    }

    /**
     * POST (sem id) ou PUT (com id). Devolve a despesa como foi gravada pela API.
     * Em 400 lança a resposta da API; use errosPorCampo() para ler as mensagens.
     */
    public static Despesa salvar(Despesa d) throws Exception {
        // Só os campos de entrada: total e rótulo são da API
        JsonObject corpo = new JsonObject();
        corpo.addProperty("nome", d.getNome());
        corpo.addProperty("descricao", d.getDescricao());
        corpo.addProperty("data", d.getData() != null ? d.getData().toString() : null);
        corpo.addProperty("tipo", d.getTipo());
        corpo.addProperty("quantidade", d.getQuantidade());
        corpo.addProperty("valorUnitario", d.getValorUnitario());
        String payload = corpo.toString();

        String resposta = (d.getId() != null)
                ? ApiClient.putOuFalha("/despesas/" + d.getId(), payload)
                : ApiClient.postOuFalha("/despesas", payload);
        return ApiClient.GSON.fromJson(resposta, Despesa.class);
    }

    /** DELETE /despesas/{id}: exclusão física (RN14). */
    public static void excluir(int id) throws Exception {
        ApiClient.delete("/despesas/" + id);
    }

    /** "Bolas — 3 un. — Total R$ 360,00", usado nas confirmações. */
    public static String resumo(Despesa d) {
        return d.getNome() + " — " + d.getQuantidade() + " un. — Total " + MoedaUtil.formatar(d.getTotal());
    }

    /**
     * Lê o erro da API: { "erros": { "campo": "mensagem" } } ou { "mensagem": "..." }.
     * Erros sem campo ficam com a chave "". Nunca devolve stack trace.
     */
    public static Map<String, String> errosPorCampo(Exception ex) {
        Map<String, String> erros = new LinkedHashMap<>();
        String texto = ex.getMessage();

        if (ex instanceof ConnectException || ex instanceof HttpTimeoutException) {
            erros.put("", "Não foi possível conectar à API. Verifique a internet e tente de novo.");
            return erros;
        }
        if (texto == null || texto.isBlank()) {
            erros.put("", "Erro inesperado ao falar com a API (" + ex.getClass().getSimpleName() + ").");
            return erros;
        }

        try {
            JsonElement json = JsonParser.parseString(texto);
            if (json.isJsonObject()) {
                JsonObject obj = json.getAsJsonObject();
                if (obj.has("erros") && obj.get("erros").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : obj.getAsJsonObject("erros").entrySet()) {
                        erros.put(e.getKey(), e.getValue().getAsString());
                    }
                    if (!erros.isEmpty()) {
                        return erros;
                    }
                }
                if (obj.has("mensagem")) {
                    erros.put("", obj.get("mensagem").getAsString());
                    return erros;
                }
            }
        } catch (Exception naoEraJson) {
            // segue com o texto como veio (ex.: mensagem da chave de acesso)
        }
        erros.put("", texto);
        return erros;
    }

    /** As mensagens de errosPorCampo() em uma lista, uma por linha. */
    public static String mensagemDeErro(Exception ex) {
        Map<String, String> erros = errosPorCampo(ex);
        if (erros.size() == 1) {
            return erros.values().iterator().next();
        }
        StringBuilder sb = new StringBuilder();
        for (String msg : erros.values()) {
            sb.append("• ").append(msg).append('\n');
        }
        return sb.toString().trim();
    }
}
