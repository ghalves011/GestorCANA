import '../../../core/utils/date_format_utils.dart';

/// Regras do cadastro de jogador conferidas no app antes de enviar (a API confere de novo).
class JogadorRegras {
  JogadorRegras._();

  static const String msgAdmissaoObrigatoria = 'Data de admissão é obrigatória (dd/mm/aaaa).';

  /// A data de admissão é obrigatória: o lote de contribuições começa no mês dela.
  /// Devolve a mensagem de erro, ou null se a data for válida.
  static String? validarAdmissao(String texto) =>
      DateFormatUtils.ler(texto) == null ? msgAdmissaoObrigatoria : null;
}
