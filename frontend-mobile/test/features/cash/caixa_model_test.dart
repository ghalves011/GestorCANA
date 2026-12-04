import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/cash/models/caixa.dart';

void main() {
  group('Modelos do caixa (JSON da API, em centavos)', () {
    test('Saldo negativo vem marcado e em centavos exatos', () {
      final SaldoCaixa s = SaldoCaixa.fromJson(<String, dynamic>{
        'totalEntradas': 19700.0,
        'totalSaidas': 21520.1,
        'saldo': -1820.1,
        'negativo': true,
      });
      expect(s.entradasCentavos, 1970000);
      expect(s.saidasCentavos, 2152010);
      expect(s.saldoCentavos, -182010);
      expect(s.negativo, isTrue);
    });

    test('Resumo: meses e total do ano', () {
      final ResumoCaixa r = ResumoCaixa.fromJson(<String, dynamic>{
        'ano': 2026,
        'saldoAnterior': 0,
        'meses': <Map<String, dynamic>>[
          <String, dynamic>{
            'mes': 6, 'nomeMes': 'Junho', 'entradas': 13950.0, 'saidas': 0,
            'saldoMes': 13950.0, 'saldoAcumulado': 13950.0,
          },
          <String, dynamic>{
            'mes': 7, 'entradas': 0, 'saidas': 100.5, 'saldoMes': -100.5, 'saldoAcumulado': 13849.5,
          },
        ],
        'totalEntradas': 13950.0,
        'totalSaidas': 100.5,
        'saldoAno': 13849.5,
        'saldoFinal': 13849.5,
      });
      expect(r.meses, hasLength(2));
      expect(r.meses[0].nomeMes, 'Junho');
      expect(r.meses[1].nomeMes, 'Julho'); // sem nomeMes na resposta: usa a lista local
      expect(r.meses[1].saldoMesCentavos, -10050);
      expect(r.saldoFinalCentavos, 1384950);
    });

    test('Prestação de contas guarda o texto como veio', () {
      final PrestacaoContas p = PrestacaoContas.fromJson(<String, dynamic>{
        'ano': 2026, 'mes': 11, 'referencia': 'Novembro/2026',
        'adimplentes': 24, 'inadimplentes': 22, 'dm': 3, 'texto': '*Prestação* 🔵🔴\n✅ Adimplentes: 24',
      });
      expect(p.referencia, 'Novembro/2026');
      expect(p.dm, 3);
      expect(p.texto, '*Prestação* 🔵🔴\n✅ Adimplentes: 24');
    });
  });

  group('formatarSaldo', () {
    test('Sinal antes do R\$, igual ao desktop e à API', () {
      expect(formatarSaldo(106000), 'R\$ 1.060,00');
      expect(formatarSaldo(-5000), '-R\$ 50,00');
      expect(formatarSaldo(0), 'R\$ 0,00');
    });
  });

  group('mesesFinalizados (só anteriores ao mês atual em São Paulo)', () {
    test('Em 04/12/2026 o primeiro é Novembro/2026 e não há dezembro', () {
      final List<MesReferencia> meses = mesesFinalizados(agora: DateTime.utc(2026, 12, 4, 13));
      expect(meses.first, const MesReferencia(2026, 11));
      expect(meses.first.rotulo, 'Novembro/2026');
      expect(meses, isNot(contains(const MesReferencia(2026, 12))));
      expect(meses, hasLength(36));
      expect(meses.last, const MesReferencia(2023, 12));
    });

    test('Em janeiro, o primeiro é dezembro do ano anterior', () {
      expect(mesesFinalizados(agora: DateTime.utc(2027, 1, 10, 12)).first, const MesReferencia(2026, 12));
    });

    test('01/12 às 01h UTC ainda é 30/11 em São Paulo: novembro não está finalizado', () {
      final List<MesReferencia> meses = mesesFinalizados(agora: DateTime.utc(2026, 12, 1, 1));
      expect(meses.first, const MesReferencia(2026, 10));
    });
  });
}
