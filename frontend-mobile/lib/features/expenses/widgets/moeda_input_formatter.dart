import 'package:flutter/services.dart';

import '../models/dinheiro.dart';

/// Máscara de dinheiro pt-BR que preenche pelos centavos, como em app de banco:
/// digitar 1, 2, 0, 0, 0 mostra 0,01 → 0,12 → 1,20 → 12,00 → 120,00.
/// Só aceita dígitos e para em R$ 99.999.999,99 (limite do NUMERIC(10,2)).
class MoedaInputFormatter extends TextInputFormatter {
  @override
  TextEditingValue formatEditUpdate(TextEditingValue oldValue, TextEditingValue newValue) {
    final int? centavos = Dinheiro.lerDigitado(newValue.text);
    if (centavos == null || centavos == 0) {
      return const TextEditingValue();
    }
    if (centavos > Dinheiro.maxCentavos) {
      return oldValue;
    }
    final String texto = Dinheiro.formatarSemSimbolo(centavos);
    return TextEditingValue(text: texto, selection: TextSelection.collapsed(offset: texto.length));
  }
}
