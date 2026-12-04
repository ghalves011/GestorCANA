import '../../expenses/models/dinheiro.dart';
import 'contribuicao_linha.dart';

/// Coluna "Jogador": apelido (padrão) ou nome completo.
enum ExibicaoJogador { apelido, nome }

/// Regras de D.M e desconto do lado da tela, iguais às da API e do desktop.
class ContribuicaoRegras {
  ContribuicaoRegras._();

  /// Texto mostrado para o jogador conforme o seletor.
  static String textoExibido(ContribuicaoLinha l, ExibicaoJogador e) =>
      e == ExibicaoJogador.nome ? l.nomeOuApelido : l.apelidoOuNome;

  /// O outro valor (exibindo o apelido, o nome; e vice-versa).
  static String textoAlternativo(ContribuicaoLinha l, ExibicaoJogador e) {
    if (e == ExibicaoJogador.nome) {
      return l.temApelido ? l.apelidoOuNome : '(sem apelido cadastrado)';
    }
    return l.nomeOuApelido;
  }

  /// Ordena pelo texto exibido, sem diferenciar maiúsculas.
  static List<ContribuicaoLinha> ordenar(List<ContribuicaoLinha> linhas, ExibicaoJogador e) {
    final List<ContribuicaoLinha> copia = List<ContribuicaoLinha>.of(linhas);
    copia.sort((ContribuicaoLinha a, ContribuicaoLinha b) =>
        textoExibido(a, e).toLowerCase().compareTo(textoExibido(b, e).toLowerCase()));
    return copia;
  }

  // --- Opções do toque longo (habilitadas conforme a situação) ---

  static bool podeMarcarDm(MesContribuicao? m) => m != null && m.pendente;
  static bool podeRemoverDm(MesContribuicao? m) => m != null && m.emDm;
  static bool podeAplicarDesconto(MesContribuicao? m) => m != null && m.pendente && !m.temDesconto;
  static bool podeAlterarDesconto(MesContribuicao? m) => m != null && m.pendente && m.temDesconto;
  static bool podeRemoverDesconto(MesContribuicao? m) => podeAlterarDesconto(m);

  /// Por que as opções estão desabilitadas (null = há opções).
  static String? motivoSemOpcoes(MesContribuicao? m) {
    if (m == null) return 'Mês sem cobrança: gere o lote do ano.';
    if (m.pago) return 'Mês pago: estorne o pagamento para alterar.';
    return null;
  }

  /// RN21: 0 <= desconto <= mensalidade. Devolve a mensagem de erro, ou null se válido.
  static String? validarDesconto(int? descontoCentavos, int mensalidadeCentavos) {
    if (descontoCentavos == null) return 'Informe o valor do desconto.';
    if (descontoCentavos < 0) return 'O desconto não pode ser negativo.';
    if (descontoCentavos > mensalidadeCentavos) {
      return 'O desconto não pode ser maior que a mensalidade (${Dinheiro.formatar(mensalidadeCentavos)}).';
    }
    return null;
  }

  /// Texto curto da célula (null = sem texto especial, mostra só o ícone).
  static String? rotuloCelula(MesContribuicao? m) {
    if (m == null) return null;
    if (m.emDm) return 'D.M';
    if (m.descontoIntegral) return 'Desc. 100%';
    if (m.temDesconto) {
      return m.pago ? Dinheiro.formatar(m.valorCentavos) : Dinheiro.formatar(m.valorDevidoCentavos);
    }
    return null;
  }

  /// Descrição completa do mês (cabeçalho do menu do toque longo).
  static String descricao(MesContribuicao? m) {
    if (m == null) return 'Cobrança não gerada';
    final String desc = m.temDesconto ? ' • Desconto de ${Dinheiro.formatar(m.descontoCentavos)}' : '';
    if (m.emDm) return 'D.M: dispensa de mensalidade (sem cobrança)$desc';
    if (m.descontoIntegral) {
      return 'Desc. 100% (${Dinheiro.formatar(m.descontoCentavos)}): sem cobrança${m.pago ? ' • Quitado' : ''}';
    }
    if (m.pago) return 'Pago ${Dinheiro.formatar(m.valorCentavos)}$desc';
    return 'Pendente • A pagar ${Dinheiro.formatar(m.valorDevidoCentavos)}$desc';
  }
}
