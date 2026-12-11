import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/matches/models/temporada.dart';
import 'package:gestorcana_mobile/features/matches/providers/season_provider.dart';

Temporada _t(int ano, String? status) => Temporada(id: ano, ano: ano, status: status);

void main() {
  test('Padrão é a vigente da API, qualquer que seja o ano do relógio', () {
    // Nenhum destes anos é o do relógio: se a regra usasse DateTime.now(), falharia
    final List<Temporada> lista = <Temporada>[_t(2062, 'ENCERRADA'), _t(2061, 'VIGENTE'), _t(2060, 'ENCERRADA')];
    expect(temporadaSelecionada(lista, null)!.ano, 2061);
    expect(temporadaSelecionada(lista, 2060)!.ano, 2060);
    expect(temporadaSelecionada(lista, 1999)!.ano, 2061, reason: 'escolha que não existe volta ao padrão');
  });

  test('Sem vigente usa a mais recente; sem temporadas, nenhuma', () {
    expect(temporadaSelecionada(<Temporada>[_t(2026, 'ENCERRADA'), _t(2025, 'ENCERRADA')], null)!.ano, 2026);
    expect(temporadaSelecionada(<Temporada>[], null), isNull);
  });

  test('Contribuições: acrescenta só o ano seguinte à vigente', () {
    expect(comAnoSeguinte(<Temporada>[_t(2026, 'VIGENTE')]).map((Temporada t) => t.ano), <int>[2027, 2026]);
    expect(
      comAnoSeguinte(<Temporada>[_t(2027, 'VIGENTE'), _t(2026, 'ENCERRADA')]).map((Temporada t) => t.rotulo),
      <String>['2028', '2027 (vigente)', '2026 (encerrada)'],
    );
  });

  test('Temporada lê e devolve o status da API', () {
    final Temporada t = Temporada.fromJson(<String, dynamic>{'id': 2026, 'ano': 2026, 'status': 'ENCERRADA'});
    expect(t.encerrada, isTrue);
    expect(t.vigente, isFalse);
    expect(t.toJson()['status'], 'ENCERRADA');
  });
}
