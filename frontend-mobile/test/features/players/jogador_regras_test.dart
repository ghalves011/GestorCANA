import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/players/models/jogador_regras.dart';

void main() {
  group('JogadorRegras.validarAdmissao', () {
    test('vazia ou inválida: pede a data', () {
      expect(JogadorRegras.validarAdmissao(''), JogadorRegras.msgAdmissaoObrigatoria);
      expect(JogadorRegras.validarAdmissao('   '), JogadorRegras.msgAdmissaoObrigatoria);
      expect(JogadorRegras.validarAdmissao('07/2026'), JogadorRegras.msgAdmissaoObrigatoria);
      expect(JogadorRegras.validarAdmissao('ab/cd/efgh'), JogadorRegras.msgAdmissaoObrigatoria);
    });

    test('data dd/mm/aaaa: ok', () {
      expect(JogadorRegras.validarAdmissao('07/12/2026'), isNull);
      expect(JogadorRegras.validarAdmissao(' 01/01/2020 '), isNull);
    });
  });
}
