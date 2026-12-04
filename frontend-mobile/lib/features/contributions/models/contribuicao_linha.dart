import '../../../core/network/json_helpers.dart';
import '../../expenses/models/dinheiro.dart';

/// Situação de uma contribuição mensal (RF28, RN19).
enum SituacaoContribuicao {
  pendente,
  pago,
  dm;

  static SituacaoContribuicao deJson(dynamic valor) {
    switch ((valor ?? '').toString().toUpperCase()) {
      case 'PAGO':
        return SituacaoContribuicao.pago;
      case 'DM':
        return SituacaoContribuicao.dm;
      default:
        return SituacaoContribuicao.pendente;
    }
  }
}

/// Um mês da matriz detalhada (GET /contribuicoes/detalhada).
/// Valores em centavos inteiros, como nas despesas (RNF11).
class MesContribuicao {
  const MesContribuicao({
    required this.mes,
    required this.situacao,
    required this.mensalidadeCentavos,
    required this.descontoCentavos,
    required this.valorDevidoCentavos,
    required this.valorCentavos,
    required this.divida,
    required this.descontoIntegral,
  });

  final int mes;
  final SituacaoContribuicao situacao;
  final int mensalidadeCentavos;
  final int descontoCentavos;
  final int valorDevidoCentavos;
  final int valorCentavos;

  /// Só PENDENTE com valor devido > 0 é dívida (RN20/RN21).
  final bool divida;

  /// Desconto de 100% ("Desc. 100%"), diferente do D.M.
  final bool descontoIntegral;

  bool get pendente => situacao == SituacaoContribuicao.pendente;
  bool get pago => situacao == SituacaoContribuicao.pago;
  bool get emDm => situacao == SituacaoContribuicao.dm;
  bool get temDesconto => descontoCentavos > 0;

  factory MesContribuicao.fromJson(Map<String, dynamic> json) {
    return MesContribuicao(
      mes: parseFlexibleInt(json['mes']),
      situacao: SituacaoContribuicao.deJson(json['situacao']),
      mensalidadeCentavos: Dinheiro.centavosDeJson(json['mensalidade']),
      descontoCentavos: Dinheiro.centavosDeJson(json['desconto']),
      valorDevidoCentavos: Dinheiro.centavosDeJson(json['valorDevido']),
      valorCentavos: Dinheiro.centavosDeJson(json['valor']),
      divida: parseFlexibleBool(json['divida']),
      descontoIntegral: parseFlexibleBool(json['descontoIntegral']),
    );
  }
}

/// Uma linha da matriz: jogador + 12 meses (null = cobrança não gerada).
/// Goleiros e avulsos (isentos de mensalidade) já vêm de fora pela API.
class ContribuicaoLinha {
  const ContribuicaoLinha({
    required this.jogadorId,
    required this.nome,
    required this.apelido,
    required this.nomeCompleto,
    required this.meses,
  });

  final int jogadorId;

  /// Nome de exibição padrão da API (apelido; o nome se não houver apelido).
  final String nome;
  final String? apelido;
  final String? nomeCompleto;

  /// 12 posições, índice 0 = janeiro.
  final List<MesContribuicao?> meses;

  bool get temApelido => apelido != null && apelido!.trim().isNotEmpty;

  /// Apelido; sem apelido, o nome.
  String get apelidoOuNome => temApelido ? apelido!.trim() : nomeOuApelido;

  /// Nome completo; se a API não mandar, o nome de exibição.
  String get nomeOuApelido {
    final String? n = nomeCompleto?.trim();
    if (n != null && n.isNotEmpty) return n;
    return nome.trim().isNotEmpty ? nome.trim() : 'Jogador $jogadorId';
  }

  MesContribuicao? mes(int mesUm) => meses[mesUm - 1];

  factory ContribuicaoLinha.fromJson(dynamic json) {
    if (json is! Map) {
      throw FormatException('Linha de contribuição inválida: $json');
    }
    final Map<String, dynamic> m = Map<String, dynamic>.from(json);
    final List<dynamic> brutos = (m['meses'] as List<dynamic>?) ?? const <dynamic>[];
    return ContribuicaoLinha(
      jogadorId: parseFlexibleInt(m['jogadorId']),
      nome: (m['nome'] ?? '').toString(),
      apelido: m['apelido']?.toString(),
      nomeCompleto: m['nomeCompleto']?.toString(),
      meses: List<MesContribuicao?>.generate(12, (int i) {
        final dynamic bruto = i < brutos.length ? brutos[i] : null;
        return bruto is Map ? MesContribuicao.fromJson(Map<String, dynamic>.from(bruto)) : null;
      }),
    );
  }
}
