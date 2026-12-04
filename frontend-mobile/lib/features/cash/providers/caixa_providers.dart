import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../data/caixa_repository.dart';
import '../models/caixa.dart';

final Provider<CaixaRepository> caixaRepositoryProvider = Provider<CaixaRepository>(
  (Ref ref) => CaixaRepository(ref.watch(dioProvider)),
);

/// Saldo acumulado desde o início (GET /caixa/saldo).
final FutureProvider<SaldoCaixa> saldoCaixaProvider = FutureProvider<SaldoCaixa>((Ref ref) {
  return ref.watch(caixaRepositoryProvider).saldo();
});

/// Resumo mês a mês do ano (GET /caixa/resumo?ano=).
final resumoCaixaProvider = FutureProvider.family<ResumoCaixa, int>((Ref ref, int ano) {
  return ref.watch(caixaRepositoryProvider).resumo(ano);
});
