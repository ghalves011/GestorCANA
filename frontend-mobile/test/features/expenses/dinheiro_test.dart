import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/expenses/models/dinheiro.dart';
import 'package:gestorcana_mobile/features/expenses/widgets/moeda_input_formatter.dart';

void main() {
  group('Dinheiro', () {
    test('formata em pt-BR com separador de milhar', () {
      expect(Dinheiro.formatar(36000), 'R\$ 360,00');
      expect(Dinheiro.formatar(1), 'R\$ 0,01');
      expect(Dinheiro.formatar(123456), 'R\$ 1.234,56');
      expect(Dinheiro.formatar(Dinheiro.maxCentavos), 'R\$ 99.999.999,99');
      expect(Dinheiro.formatarSemSimbolo(100000000), '1.000.000,00');
    });

    test('lê o número da API sem erro de arredondamento', () {
      expect(Dinheiro.centavosDeJson(120), 12000);
      expect(Dinheiro.centavosDeJson(120.0), 12000);
      expect(Dinheiro.centavosDeJson(0.1), 10);
      expect(Dinheiro.centavosDeJson(0.29), 29); // 0.29 * 100 = 28.999999999999996
      expect(Dinheiro.centavosDeJson(99999999.99), 9999999999);
      expect(Dinheiro.centavosDeJson('120.5'), 12050);
      expect(Dinheiro.centavosDeJson('-0.50'), -50);
      expect(Dinheiro.centavosDeJson(null), 0);
    });

    test('envia para a API o valor exato', () {
      expect(Dinheiro.paraJson(12000), 120);
      expect(Dinheiro.paraJson(12050).toString(), '120.5');
      expect(Dinheiro.paraJson(29).toString(), '0.29');
      expect(Dinheiro.paraJson(Dinheiro.maxCentavos).toString(), '99999999.99');
    });

    test('RF16: total em centavos é exato (3 × 0,10 = 0,30; 3 × 120,00 = 360,00)', () {
      expect(Dinheiro.formatar(3 * Dinheiro.lerDigitado('0,10')!), 'R\$ 0,30');
      expect(Dinheiro.formatar(3 * Dinheiro.lerDigitado('120,00')!), 'R\$ 360,00');
    });

    test('lê o texto digitado no campo com máscara', () {
      expect(Dinheiro.lerDigitado('1.234,56'), 123456);
      expect(Dinheiro.lerDigitado(''), isNull);
    });
  });

  group('MoedaInputFormatter', () {
    final MoedaInputFormatter f = MoedaInputFormatter();
    TextEditingValue digitar(String texto, [String antes = '']) =>
        f.formatEditUpdate(TextEditingValue(text: antes), TextEditingValue(text: texto));

    test('preenche pelos centavos', () {
      expect(digitar('1').text, '0,01');
      expect(digitar('12').text, '0,12');
      expect(digitar('12000').text, '120,00');
      expect(digitar('123456').text, '1.234,56');
    });

    test('ignora letras e símbolos; zero vira vazio', () {
      expect(digitar('1a2,0.0x0').text, '120,00');
      expect(digitar('000').text, '');
    });

    test('não passa de R\$ 99.999.999,99', () {
      expect(digitar('99999999999', '99.999.999,99').text, '99.999.999,99');
    });
  });
}
