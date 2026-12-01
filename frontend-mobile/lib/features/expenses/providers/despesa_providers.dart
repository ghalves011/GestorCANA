import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../data/despesa_repository.dart';
import '../models/despesa.dart';
import '../models/tipo_despesa.dart';

final Provider<DespesaRepository> despesaRepositoryProvider = Provider<DespesaRepository>(
  (Ref ref) => DespesaRepository(ref.watch(dioProvider)),
);

/// Tipos do dropdown (GET /despesas/tipos).
final FutureProvider<List<TipoDespesa>> tiposDespesaProvider = FutureProvider<List<TipoDespesa>>((Ref ref) {
  return ref.watch(despesaRepositoryProvider).listarTipos();
});

/// Mês/ano da pesquisa. O filtro de tipo é aplicado na tela, sobre o mês carregado.
class PeriodoDespesa {
  const PeriodoDespesa({required this.ano, required this.mes});

  final int ano;
  final int mes;

  DateTime get inicio => DateTime(ano, mes, 1);

  /// Dia 0 do mês seguinte = último dia deste mês.
  DateTime get fim => DateTime(ano, mes + 1, 0);

  @override
  bool operator ==(Object other) => other is PeriodoDespesa && other.ano == ano && other.mes == mes;

  @override
  int get hashCode => Object.hash(ano, mes);
}

final despesasDoPeriodoProvider =
    FutureProvider.family<List<Despesa>, PeriodoDespesa>((Ref ref, PeriodoDespesa periodo) {
  return ref.watch(despesaRepositoryProvider).listar(inicio: periodo.inicio, fim: periodo.fim);
});
