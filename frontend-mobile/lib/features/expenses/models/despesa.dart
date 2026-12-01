import '../../../core/network/json_helpers.dart';
import 'dinheiro.dart';

/// Despesa como a API devolve (RF13). Valores em centavos (ver Dinheiro).
/// O total vem calculado pela API (RF16); o app não envia o total.
class Despesa {
  Despesa({
    this.id,
    required this.nome,
    this.descricao,
    required this.data,
    required this.tipo,
    this.tipoRotulo,
    required this.quantidade,
    required this.valorUnitarioCentavos,
    int? totalCentavos,
  }) : totalCentavos = totalCentavos ?? valorUnitarioCentavos * quantidade;

  factory Despesa.fromJson(Map<String, dynamic> json) {
    return Despesa(
      id: json['id'] == null ? null : parseFlexibleInt(json['id']),
      nome: (json['nome'] ?? '').toString(),
      descricao: json['descricao']?.toString(),
      data: parseFlexibleDate(json['data']) ?? DateTime(1970),
      tipo: (json['tipo'] ?? '').toString(),
      tipoRotulo: json['tipoRotulo']?.toString(),
      quantidade: parseFlexibleInt(json['quantidade']),
      valorUnitarioCentavos: Dinheiro.centavosDeJson(json['valorUnitario']),
      totalCentavos: json['total'] == null ? null : Dinheiro.centavosDeJson(json['total']),
    );
  }

  final int? id;
  final String nome;
  final String? descricao;
  final DateTime data;
  final String tipo;
  final String? tipoRotulo;
  final int quantidade;
  final int valorUnitarioCentavos;
  final int totalCentavos;

  /// Rótulo do tipo para exibir; cai no valor do enum se a API não mandou.
  String get tipoExibir => (tipoRotulo == null || tipoRotulo!.isEmpty) ? tipo : tipoRotulo!;

  /// "Bolas — 3 un. — Total R$ 360,00", igual à confirmação do desktop.
  String get resumo => '$nome — $quantidade un. — Total ${Dinheiro.formatar(totalCentavos)}';
}

/// Corpo do POST/PUT: só os campos de entrada. Campos não preenchidos vão
/// como null, para a API responder a mensagem de cada um (RNF16).
Map<String, dynamic> despesaRequestJson({
  required String nome,
  required String? descricao,
  required DateTime? data,
  required String? tipo,
  required int? quantidade,
  required int? valorUnitarioCentavos,
}) {
  final String nomeLimpo = nome.trim();
  final String descricaoLimpa = (descricao ?? '').trim();
  return <String, dynamic>{
    'nome': nomeLimpo,
    'descricao': descricaoLimpa.isEmpty ? null : descricaoLimpa,
    'data': toDateOnlyString(data),
    'tipo': tipo,
    'quantidade': quantidade,
    'valorUnitario': valorUnitarioCentavos == null ? null : Dinheiro.paraJson(valorUnitarioCentavos),
  };
}

/// "Hoje" no fuso de America/Sao_Paulo (RN07), qualquer que seja o fuso do
/// aparelho. O Brasil não tem horário de verão desde 2019, então São Paulo
/// é sempre UTC−3. Assim o seletor de data nunca oferece um dia que a API
/// recusaria como "futuro".
DateTime hojeEmSaoPaulo({DateTime? agora}) {
  final DateTime sp = (agora ?? DateTime.now()).toUtc().subtract(const Duration(hours: 3));
  return DateTime(sp.year, sp.month, sp.day);
}
