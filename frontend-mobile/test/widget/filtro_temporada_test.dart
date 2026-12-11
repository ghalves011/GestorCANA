import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/core/network/api_exception.dart';
import 'package:gestorcana_mobile/features/matches/data/partida_repository.dart';
import 'package:gestorcana_mobile/features/matches/models/grid_historico_row.dart';
import 'package:gestorcana_mobile/features/matches/models/partida.dart';
import 'package:gestorcana_mobile/features/matches/providers/partida_providers.dart';
import 'package:gestorcana_mobile/features/matches/screens/match_history_screen.dart';
import 'package:gestorcana_mobile/features/matches/screens/match_live_screen.dart';
import 'package:gestorcana_mobile/features/statistics/data/estatistica_repository.dart';
import 'package:gestorcana_mobile/features/statistics/models/estatistica_row.dart';
import 'package:gestorcana_mobile/features/statistics/providers/estatistica_providers.dart';
import 'package:gestorcana_mobile/features/statistics/screens/statistics_screen.dart';

import '../support/temporadas_falsas.dart';

const String _encerrada = 'A temporada 2026 está encerrada e é somente leitura.';

/// Uma partida por temporada, com o nome dela.
class _PartidasFalsas extends PartidaRepository {
  _PartidasFalsas() : super(Dio());

  final List<int?> consultadas = <int?>[];

  @override
  Future<List<Partida>> listar({int? temporada}) async {
    consultadas.add(temporada);
    return <Partida>[
      Partida.novo(temporadaId: temporada!)
        ..id = temporada
        ..nomePartida = 'Jogo de $temporada',
    ];
  }

  // A temporada foi encerrada em outro aparelho com esta tela aberta
  @override
  Future<void> excluir(int id) async => throw ApiException(_encerrada, statusCode: 409);

  @override
  Future<bool> editar({
    required Partida partida,
    required List<List<dynamic>> gridAzul,
    required List<List<dynamic>> gridVermelho,
  }) async =>
      throw ApiException(_encerrada, statusCode: 409);

  @override
  Future<List<GridHistoricoRow>> gridHistorico({required Partida partida, required String time}) async =>
      <GridHistoricoRow>[];
}

class _EstatisticasFalsas extends EstatisticaRepository {
  _EstatisticasFalsas() : super(Dio());

  final List<int> consultadas = <int>[];

  @override
  Future<List<EstatisticaRow>> listar({required int temporada}) async {
    consultadas.add(temporada);
    return <EstatisticaRow>[];
  }
}

/// Servidor que recusa tudo com o 409 da API (texto simples).
class _Servidor409 implements HttpClientAdapter {
  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    return ResponseBody.fromBytes(
      utf8.encode(_encerrada),
      409,
      headers: <String, List<String>>{
        Headers.contentTypeHeader: <String>['text/plain;charset=UTF-8'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

PartidaRepository _repositorio409() =>
    PartidaRepository(Dio(BaseOptions(baseUrl: 'http://api.teste'))..httpClientAdapter = _Servidor409());

Future<void> _abrir(WidgetTester tester, Widget tela, List<Override> overrides) async {
  tester.view.physicalSize = const Size(1080, 2400);
  tester.view.devicePixelRatio = 3;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(ProviderScope(overrides: overrides, child: MaterialApp(home: tela)));
  await tester.pumpAndSettle();
}

Future<_PartidasFalsas> _abrirPartidas(WidgetTester tester, TemporadaRepositoryFalso temporadas) async {
  final _PartidasFalsas repo = _PartidasFalsas();
  await _abrir(tester, const MatchHistoryScreen(), <Override>[
    partidaRepositoryProvider.overrideWithValue(repo),
    temporadaRepositoryProvider.overrideWithValue(temporadas),
  ]);
  return repo;
}

void main() {
  testWidgets('Partidas: o filtro vem da API, abre na vigente e troca de temporada', (WidgetTester tester) async {
    final _PartidasFalsas repo = await _abrirPartidas(tester, TemporadaRepositoryFalso.depoisDaVirada());
    expect(repo.consultadas, <int>[2027]);
    expect(find.text('2027 (vigente)'), findsOneWidget);
    expect(find.text('Jogo de 2027'), findsOneWidget);
    expect(find.textContaining('somente leitura'), findsNothing);

    await escolherTemporada(tester, '2026 (encerrada)');
    expect(repo.consultadas.last, 2026);
    expect(find.text('Jogo de 2026'), findsOneWidget);
    expect(find.text('Jogo de 2027'), findsNothing);
  });

  testWidgets('Partidas: antes da virada só existe 2026, vigente', (WidgetTester tester) async {
    final _PartidasFalsas repo = await _abrirPartidas(tester, TemporadaRepositoryFalso.antesDaVirada());
    expect(repo.consultadas, <int>[2026]);
    expect(find.text('2026 (vigente)'), findsOneWidget);
  });

  testWidgets('Temporada encerrada: aviso e nada de Editar/Excluir; na vigente os dois aparecem',
      (WidgetTester tester) async {
    await _abrirPartidas(tester, TemporadaRepositoryFalso.depoisDaVirada());
    await tester.tap(find.byIcon(Icons.more_vert));
    await tester.pumpAndSettle();
    expect(find.text('Editar'), findsOneWidget);
    expect(find.text('Excluir'), findsOneWidget);
    await tester.tapAt(const Offset(5, 5)); // fecha o menu
    await tester.pumpAndSettle();

    await escolherTemporada(tester, '2026 (encerrada)');
    expect(find.text('Temporada 2026 encerrada — somente leitura'), findsOneWidget);
    await tester.tap(find.byIcon(Icons.more_vert));
    await tester.pumpAndSettle();
    expect(find.text('Ver'), findsOneWidget);
    expect(find.text('Editar'), findsNothing);
    expect(find.text('Excluir'), findsNothing);
  });

  testWidgets('409 ao excluir: a mensagem da API aparece', (WidgetTester tester) async {
    await _abrirPartidas(tester, TemporadaRepositoryFalso.antesDaVirada());
    await tester.tap(find.byIcon(Icons.more_vert));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Excluir'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Excluir').last);
    await tester.pumpAndSettle();
    expect(find.text(_encerrada), findsOneWidget);
  });

  testWidgets('409 ao salvar a edição de uma partida: a mensagem da API aparece', (WidgetTester tester) async {
    final Partida partida = Partida.novo(temporadaId: 2026)
      ..id = 1
      ..nomePartida = 'Final'
      ..dataPartida = DateTime(2026, 12, 6);
    await _abrir(tester, MatchLiveScreen(args: MatchLiveArgs(partida: partida, liveMode: false, editMode: true)), <Override>[
      partidaRepositoryProvider.overrideWithValue(_PartidasFalsas()),
    ]);

    await tester.tap(find.textContaining(RegExp('salvar', caseSensitive: false)).last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Salvar').last);
    // Sem pumpAndSettle: o botão fica com o indicador girando até o aviso ser fechado
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('Erro ao salvar'), findsOneWidget);
    expect(find.text(_encerrada), findsOneWidget);
  });

  test('409 da API em finalizar, editar e excluir chega como a mensagem dela', () async {
    final PartidaRepository repo = _repositorio409();
    final Partida p = Partida.novo(temporadaId: 2026)..id = 1;
    final Matcher recusa = throwsA(
      isA<ApiException>()
          .having((ApiException e) => e.statusCode, 'status', 409)
          .having((ApiException e) => e.message, 'mensagem', _encerrada),
    );
    await expectLater(repo.finalizar(partida: p, gridAzul: <List<dynamic>>[], gridVermelho: <List<dynamic>>[]), recusa);
    await expectLater(repo.editar(partida: p, gridAzul: <List<dynamic>>[], gridVermelho: <List<dynamic>>[]), recusa);
    await expectLater(repo.excluir(1), recusa);
  });

  testWidgets('Estatísticas: abre na vigente e troca para a encerrada, com o aviso', (WidgetTester tester) async {
    final _EstatisticasFalsas repo = _EstatisticasFalsas();
    await _abrir(tester, const StatisticsScreen(), <Override>[
      estatisticaRepositoryProvider.overrideWithValue(repo),
      temporadaRepositoryProvider.overrideWithValue(TemporadaRepositoryFalso.depoisDaVirada()),
    ]);
    expect(repo.consultadas, <int>[2027]);
    await escolherTemporada(tester, '2026 (encerrada)');
    expect(repo.consultadas.last, 2026);
    expect(find.text('Temporada 2026 encerrada — somente leitura'), findsOneWidget);
  });
}
