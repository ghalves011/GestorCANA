package br.com.cana.service;

import br.com.cana.model.PrestacaoContas;
import br.com.cana.model.ResumoCaixa;
import br.com.cana.model.SaldoCaixa;

/**
 * Ponto central para o caixa vindo da API (RF20, RF21, RF31).
 * Todas as rotas de /caixa exigem a chave de acesso, inclusive as consultas;
 * o ApiClient já envia o cabeçalho. Sem a chave, a mensagem é ApiClient.MENSAGEM_SEM_CHAVE.
 * Os erros vêm no mesmo formato das despesas: use DespesaService.mensagemDeErro(ex).
 */
public class CaixaService {

    private CaixaService() {
    }

    /** GET /caixa/saldo */
    public static SaldoCaixa saldo() throws Exception {
        return ApiClient.GSON.fromJson(ApiClient.getOuFalha("/caixa/saldo"), SaldoCaixa.class);
    }

    /** GET /caixa/resumo?ano= */
    public static ResumoCaixa resumo(int ano) throws Exception {
        return ApiClient.GSON.fromJson(ApiClient.getOuFalha("/caixa/resumo?ano=" + ano), ResumoCaixa.class);
    }

    /** GET /caixa/prestacao-contas?ano=&mes= (só meses já finalizados; a API recusa os outros). */
    public static PrestacaoContas prestacaoContas(int ano, int mes) throws Exception {
        String json = ApiClient.getOuFalha("/caixa/prestacao-contas?ano=" + ano + "&mes=" + mes);
        return ApiClient.GSON.fromJson(json, PrestacaoContas.class);
    }
}
