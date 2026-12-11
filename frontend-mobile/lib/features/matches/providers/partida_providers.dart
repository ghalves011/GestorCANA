import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../data/partida_repository.dart';
import '../data/temporada_repository.dart';
import '../models/partida.dart';

final Provider<PartidaRepository> partidaRepositoryProvider = Provider<PartidaRepository>(
  (Ref ref) => PartidaRepository(ref.watch(dioProvider)),
);

final Provider<TemporadaRepository> temporadaRepositoryProvider = Provider<TemporadaRepository>(
  (Ref ref) => TemporadaRepository(ref.watch(dioProvider)),
);

/// Partidas de uma temporada (Temporada.id). autoDispose: a lista é buscada de novo a cada
/// abertura da tela, então uma partida recém-finalizada já aparece.
final partidasPorTemporadaProvider =
    FutureProvider.autoDispose.family<List<Partida>, int>((Ref ref, int temporadaId) {
  return ref.watch(partidaRepositoryProvider).listar(temporada: temporadaId);
});

final partidaPorIdProvider = FutureProvider.family<Partida, int>((Ref ref, int id) {
  return ref.watch(partidaRepositoryProvider).obterPorId(id);
});
