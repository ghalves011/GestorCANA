/// Tipo de despesa vindo de GET /despesas/tipos (RN08). A lista não é
/// repetida no app: o dropdown é sempre montado a partir da API.
class TipoDespesa {
  const TipoDespesa({required this.valor, required this.rotulo});

  factory TipoDespesa.fromJson(Map<String, dynamic> json) {
    final String valor = (json['valor'] ?? '').toString();
    final String? rotulo = json['rotulo']?.toString();
    return TipoDespesa(valor: valor, rotulo: (rotulo == null || rotulo.isEmpty) ? valor : rotulo);
  }

  static const String outros = 'OUTROS';

  /// Ex.: "MATERIAL_ESPORTIVO" (o que é gravado).
  final String valor;

  /// Ex.: "Material esportivo" (o que aparece na tela).
  final String rotulo;

  bool get isOutros => valor == outros;

  @override
  bool operator ==(Object other) => other is TipoDespesa && other.valor == valor;

  @override
  int get hashCode => valor.hashCode;
}
