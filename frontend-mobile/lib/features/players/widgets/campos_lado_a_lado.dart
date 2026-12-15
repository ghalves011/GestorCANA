import 'package:flutter/material.dart';

/// Dois campos de formulário lado a lado (RF07: telefone e contato de emergência).
///
/// O rótulo de um campo vazio não quebra linha: se não couber, é cortado com
/// reticências. Por isso a largura dos [rotulos] é medida com a fonte e a escala de
/// texto do aparelho; quando algum não cabe na metade da largura, os campos ficam
/// um embaixo do outro.
class CamposLadoALado extends StatelessWidget {
  const CamposLadoALado({
    super.key,
    required this.esquerda,
    required this.direita,
    required this.rotulos,
  });

  final Widget esquerda;
  final Widget direita;

  /// Rótulos dos dois campos, para medir se cabem inteiros.
  final List<String> rotulos;

  static const double espaco = 12;

  /// contentPadding horizontal do tema (14 de cada lado) mais as bordas.
  static const double _folgaDoCampo = 2 * 14 + 4;

  bool _rotulosCabem(BuildContext context, double larguraCampo) {
    final TextStyle estilo = Theme.of(context).textTheme.bodyLarge ?? const TextStyle(fontSize: 16);
    final TextScaler escala = MediaQuery.textScalerOf(context);
    for (final String rotulo in rotulos) {
      final TextPainter medida = TextPainter(
        text: TextSpan(text: rotulo, style: estilo),
        textDirection: Directionality.of(context),
        textScaler: escala,
        maxLines: 1,
      )..layout();
      final double largura = medida.width;
      medida.dispose();
      if (largura + _folgaDoCampo > larguraCampo) return false;
    }
    return true;
  }

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (BuildContext context, BoxConstraints constraints) {
        final double larguraCampo = (constraints.maxWidth - espaco) / 2;
        if (_rotulosCabem(context, larguraCampo)) {
          return Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              Expanded(child: esquerda),
              const SizedBox(width: espaco),
              Expanded(child: direita),
            ],
          );
        }
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: <Widget>[esquerda, const SizedBox(height: espaco), direita],
        );
      },
    );
  }
}
