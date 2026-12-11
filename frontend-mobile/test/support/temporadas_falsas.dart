import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/matches/data/temporada_repository.dart';
import 'package:gestorcana_mobile/features/matches/models/temporada.dart';

/// Temporadas sem rede, para os testes das telas com filtro.
class TemporadaRepositoryFalso extends TemporadaRepository {
  TemporadaRepositoryFalso(this.temporadas) : super(Dio());

  TemporadaRepositoryFalso.antesDaVirada()
      : this(<Temporada>[Temporada(id: 2026, ano: 2026, status: 'VIGENTE')]);

  TemporadaRepositoryFalso.depoisDaVirada()
      : this(<Temporada>[
          Temporada(id: 2027, ano: 2027, status: 'VIGENTE'),
          Temporada(id: 2026, ano: 2026, status: 'ENCERRADA'),
        ]);

  final List<Temporada> temporadas;

  @override
  Future<List<Temporada>> listar() async => temporadas;
}

/// Abre o filtro de temporada e escolhe a opção pelo texto ("2026 (encerrada)").
Future<void> escolherTemporada(WidgetTester tester, String rotulo) async {
  await tester.tap(find.byKey(const Key('filtro-temporada')));
  await tester.pumpAndSettle();
  await tester.tap(find.text(rotulo).last);
  await tester.pumpAndSettle();
}
