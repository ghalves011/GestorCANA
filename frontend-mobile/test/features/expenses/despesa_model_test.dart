import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/expenses/models/despesa.dart';
import 'package:gestorcana_mobile/features/expenses/models/tipo_despesa.dart';
import 'package:gestorcana_mobile/features/expenses/providers/despesa_providers.dart';

void main() {
  group('Despesa.fromJson', () {
    test('lê o formato da API, com total e rótulo', () {
      final Despesa d = Despesa.fromJson(<String, dynamic>{
        'id': 7,
        'nome': 'Bolas',
        'descricao': null,
        'data': '2026-12-01',
        'tipo': 'MATERIAL_ESPORTIVO',
        'tipoRotulo': 'Material esportivo',
        'quantidade': 3,
        'valorUnitario': 120.00,
        'total': 360.00,
        'criadoEm': '2026-12-01T10:00:00.123',
      });
      expect(d.id, 7);
      expect(d.data, DateTime(2026, 12, 1));
      expect(d.valorUnitarioCentavos, 12000);
      expect(d.totalCentavos, 36000);
      expect(d.tipoExibir, 'Material esportivo');
      expect(d.resumo, 'Bolas — 3 un. — Total R\$ 360,00');
    });

    test('sem rótulo, exibe o valor do enum', () {
      final Despesa d = Despesa.fromJson(<String, dynamic>{
        'nome': 'X', 'data': '2026-01-01', 'tipo': 'OUTROS', 'quantidade': 1, 'valorUnitario': 1, //
      });
      expect(d.tipoExibir, 'OUTROS');
      expect(d.totalCentavos, 100);
    });
  });

  group('despesaRequestJson', () {
    test('só os campos de entrada; texto aparado; descrição vazia vira null', () {
      final Map<String, dynamic> corpo = despesaRequestJson(
        nome: '  Bolas ',
        descricao: '   ',
        data: DateTime(2026, 12, 1),
        tipo: 'MATERIAL_ESPORTIVO',
        quantidade: 3,
        valorUnitarioCentavos: 12050,
      );
      expect(corpo, <String, dynamic>{
        'nome': 'Bolas',
        'descricao': null,
        'data': '2026-12-01',
        'tipo': 'MATERIAL_ESPORTIVO',
        'quantidade': 3,
        'valorUnitario': 120.5,
      });
    });

    test('campos não preenchidos vão como null (a API responde campo a campo)', () {
      final Map<String, dynamic> corpo = despesaRequestJson(
        nome: '', descricao: null, data: null, tipo: null, quantidade: null, valorUnitarioCentavos: null, //
      );
      expect(corpo['tipo'], isNull);
      expect(corpo['quantidade'], isNull);
      expect(corpo['valorUnitario'], isNull);
      expect(corpo['data'], isNull);
    });
  });

  group('hojeEmSaoPaulo (RN07)', () {
    test('23h30 em Brasília (02h30 UTC do dia seguinte) ainda é hoje', () {
      expect(hojeEmSaoPaulo(agora: DateTime.utc(2026, 12, 2, 2, 30)), DateTime(2026, 12, 1));
    });

    test('03h00 UTC já é o dia seguinte em Brasília', () {
      expect(hojeEmSaoPaulo(agora: DateTime.utc(2026, 12, 2, 3)), DateTime(2026, 12, 2));
    });
  });

  test('PeriodoDespesa cobre o mês inteiro (inclusive fevereiro)', () {
    const PeriodoDespesa fev = PeriodoDespesa(ano: 2026, mes: 2);
    expect(fev.inicio, DateTime(2026, 2, 1));
    expect(fev.fim, DateTime(2026, 2, 28));
    expect(const PeriodoDespesa(ano: 2026, mes: 12).fim, DateTime(2026, 12, 31));
  });

  test('TipoDespesa identifica OUTROS', () {
    expect(TipoDespesa.fromJson(<String, dynamic>{'valor': 'OUTROS', 'rotulo': 'Outros'}).isOutros, isTrue);
    expect(const TipoDespesa(valor: 'UNIFORMES', rotulo: 'Uniformes').isOutros, isFalse);
  });
}
