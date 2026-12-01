/// Dinheiro em pt-BR para as despesas, sempre em CENTAVOS inteiros (RNF11).
///
/// O Dart não tem BigDecimal; somar ou multiplicar `double` dá erro de
/// arredondamento (0,1 + 0,2 ≠ 0,3). Por isso as contas da tela (total,
/// soma do filtro) são feitas em centavos (`int`), que é exato.
class Dinheiro {
  Dinheiro._();

  /// Maior valor que cabe em NUMERIC(10,2): R$ 99.999.999,99.
  static const int maxCentavos = 9999999999;

  /// Valor vindo da API (número JSON, ex.: 120.0 / 120.5, ou texto "120.50")
  /// para centavos. O número da API tem no máximo 2 casas, então o
  /// arredondamento só corrige a representação binária (0.1 → 0.1000000001).
  static int centavosDeJson(dynamic valor) {
    if (valor == null) return 0;
    if (valor is int) return valor * 100;
    if (valor is num) return (valor * 100).round();
    String texto = valor.toString().trim();
    if (texto.isEmpty) return 0;
    final bool negativo = texto.startsWith('-');
    if (negativo) texto = texto.substring(1);
    final List<String> partes = texto.split('.');
    final int inteiro = int.parse(partes[0].isEmpty ? '0' : partes[0]);
    final String casas = partes.length > 1 ? '${partes[1]}00'.substring(0, 2) : '00';
    final int centavos = inteiro * 100 + int.parse(casas);
    return negativo ? -centavos : centavos;
  }

  /// Centavos para o corpo da requisição: 12000 → 120, 12050 → 120.5.
  /// O Dart escreve o `double` na forma decimal mais curta, então 120.5
  /// chega à API exatamente como "120.5" (nunca 120.4999...).
  static num paraJson(int centavos) => centavos % 100 == 0 ? centavos ~/ 100 : centavos / 100;

  /// "R$ 1.234,56" (espaço comum, igual ao desktop).
  static String formatar(int centavos) => 'R\$ ${formatarSemSimbolo(centavos)}';

  /// "1.234,56": usado no campo de digitação.
  static String formatarSemSimbolo(int centavos) {
    final bool negativo = centavos < 0;
    final int abs = centavos.abs();
    final String reais = (abs ~/ 100).toString();
    final String cent = (abs % 100).toString().padLeft(2, '0');

    final StringBuffer comPontos = StringBuffer();
    for (int i = 0; i < reais.length; i++) {
      final int restantes = reais.length - i;
      comPontos.write(reais[i]);
      if (restantes > 1 && restantes % 3 == 1) comPontos.write('.');
    }
    return '${negativo ? '-' : ''}$comPontos,$cent';
  }

  /// Texto do campo com máscara ("1.234,56") para centavos; vazio → null.
  static int? lerDigitado(String texto) {
    final String digitos = texto.replaceAll(RegExp(r'[^0-9]'), '');
    if (digitos.isEmpty) return null;
    return int.parse(digitos);
  }
}
