import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../models/temporada.dart';
import 'partida_providers.dart';

/// Temporadas da API (GET /temporadas), da mais recente para a mais antiga.
/// autoDispose: cada tela aberta consulta de novo, então a virada aparece sem reiniciar o app.
final AutoDisposeFutureProvider<List<Temporada>> temporadasProvider =
    FutureProvider.autoDispose<List<Temporada>>((Ref ref) async {
  final List<Temporada> lista = List<Temporada>.of(await ref.watch(temporadaRepositoryProvider).listar());
  lista.sort((Temporada a, Temporada b) => b.ano.compareTo(a.ano));
  return lista;
});

/// Ano escolhido no filtro da tela aberta; null = padrão (a vigente). Volta ao padrão ao sair.
final AutoDisposeStateProvider<int?> anoEscolhidoProvider = StateProvider.autoDispose<int?>((Ref ref) => null);

/// A escolhida no filtro ou, sem escolha, a VIGENTE. Nunca o ano do relógio: em janeiro,
/// antes da virada, a vigente ainda é a do ano anterior. Sem vigente, a mais recente.
Temporada? temporadaSelecionada(List<Temporada> temporadas, int? anoEscolhido) {
  for (final Temporada t in temporadas) {
    if (t.ano == anoEscolhido) return t;
  }
  for (final Temporada t in temporadas) {
    if (t.vigente) return t;
  }
  return temporadas.isEmpty ? null : temporadas.first;
}

/// Opções das Contribuições: as da API mais o ano seguinte à vigente, para dar para
/// gerar o lote do próximo ano antes da virada.
List<Temporada> comAnoSeguinte(List<Temporada> temporadas) {
  for (final Temporada t in temporadas) {
    if (t.vigente && !temporadas.any((Temporada o) => o.ano > t.ano)) {
      return <Temporada>[Temporada(id: t.ano + 1, ano: t.ano + 1), ...temporadas];
    }
  }
  return temporadas;
}
