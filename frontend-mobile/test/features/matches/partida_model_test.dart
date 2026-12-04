import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/contributions/models/contribuicao_linha.dart';
import 'package:gestorcana_mobile/features/matches/models/grid_historico_row.dart';
import 'package:gestorcana_mobile/features/matches/models/partida.dart';
import 'package:gestorcana_mobile/features/statistics/models/estatistica_row.dart';

void main() {
  group('Partida.fromJson', () {
    test('parses persisted fields and leaves transient lists empty when absent', () {
      final Partida partida = Partida.fromJson(<String, dynamic>{
        'id': 7,
        'temporadaId': 1,
        'dataPartida': '2026-08-15',
        'golsTimeAzul': 3,
        'golsTimeVermelho': '2',
        'nomePartida': 'Racha de sábado',
      });

      expect(partida.id, 7);
      expect(partida.dataPartida, DateTime(2026, 8, 15));
      expect(partida.golsTimeAzul, 3);
      // golsTimeVermelho arrives as a numeric string here — must tolerate.
      expect(partida.golsTimeVermelho, 2);
      expect(partida.placarFormatado, 'AZUL 3 x 2 VERMELHO');
      expect(partida.jogadoresAzul, isEmpty);
      expect(partida.listaGeralPresenca, isEmpty);
    });

    test('hydrates transient jogadoresAzul/jogadoresVermelho when present', () {
      final Partida partida = Partida.fromJson(<String, dynamic>{
        'temporadaId': 1,
        'jogadoresAzul': <Map<String, dynamic>>[
          <String, dynamic>{'id': 1, 'nome': 'A'},
          <String, dynamic>{'id': 2, 'nome': 'B'},
        ],
      });
      expect(partida.jogadoresAzul, hasLength(2));
      expect(partida.jogadoresAzul.first.nome, 'A');
    });
  });

  group('ContribuicaoLinha.fromJson', () {
    test('lê apelido, nome completo e os 12 meses (null = cobrança não gerada)', () {
      final ContribuicaoLinha linha = ContribuicaoLinha.fromJson(<String, dynamic>{
        'jogadorId': 10,
        'nome': 'Zico',
        'apelido': 'Zico',
        'nomeCompleto': 'Arthur Antunes Coimbra',
        'meses': <dynamic>[
          <String, dynamic>{'mes': 1, 'situacao': 'PAGO', 'mensalidade': 50.0, 'desconto': 0, 'valorDevido': 50.0,
            'valor': 50.0, 'divida': false, 'descontoIntegral': false},
          <String, dynamic>{'mes': 2, 'situacao': 'DM', 'mensalidade': 50.0, 'desconto': 0, 'valorDevido': 50.0,
            'valor': 0, 'divida': false, 'descontoIntegral': false},
          <String, dynamic>{'mes': 3, 'situacao': 'PENDENTE', 'mensalidade': 50.0, 'desconto': 20.5,
            'valorDevido': 29.5, 'valor': 50.0, 'divida': true, 'descontoIntegral': false},
          null, null, null, null, null, null, null, null, null,
        ],
      });
      expect(linha.jogadorId, 10);
      expect(linha.apelidoOuNome, 'Zico');
      expect(linha.nomeOuApelido, 'Arthur Antunes Coimbra');
      expect(linha.meses, hasLength(12));
      expect(linha.mes(1)!.pago, isTrue);
      expect(linha.mes(2)!.emDm, isTrue);
      expect(linha.mes(3)!.descontoCentavos, 2050);
      expect(linha.mes(3)!.valorDevidoCentavos, 2950);
      expect(linha.mes(3)!.divida, isTrue);
      expect(linha.mes(12), isNull);
    });

    test('sem apelido nem nome completo (API antiga) usa o nome de exibição', () {
      final ContribuicaoLinha linha = ContribuicaoLinha.fromJson(<String, dynamic>{
        'jogadorId': 3, 'nome': 'Ana', 'meses': <dynamic>[],
      });
      expect(linha.apelidoOuNome, 'Ana');
      expect(linha.nomeOuApelido, 'Ana');
      expect(linha.meses, hasLength(12));
      expect(linha.meses.every((MesContribuicao? m) => m == null), isTrue);
    });

    test('lança FormatException clara quando a linha não é um objeto', () {
      expect(() => ContribuicaoLinha.fromJson(<dynamic>[1, 'nome']), throwsFormatException);
    });
  });

  group('EstatisticaRow.fromObjectArrayRow', () {
    test('parses string-wrapped ints and keeps presencaPercent as display text', () {
      final EstatisticaRow row = EstatisticaRow.fromObjectArrayRow(<dynamic>['Pelé', '15', '3', '0', '42%']);
      expect(row.apelidoOuNome, 'Pelé');
      expect(row.gols, 15);
      expect(row.cartaoAmarelo, 3);
      expect(row.cartaoVermelho, 0);
      expect(row.presencaPercent, '42%');
    });
  });

  group('GridHistoricoRow.fromObjectArrayRow', () {
    test('parses the 3-field [nomes, pos, eventos] row', () {
      final GridHistoricoRow row = GridHistoricoRow.fromObjectArrayRow(<dynamic>['João', 'ATA', '⚽ 🟨']);
      expect(row.nomes, 'João');
      expect(row.pos, 'ATA');
      expect(row.eventos, '⚽ 🟨');
    });
  });
}
