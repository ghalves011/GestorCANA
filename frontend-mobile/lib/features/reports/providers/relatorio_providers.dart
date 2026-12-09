import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../data/relatorio_repository.dart';
import '../models/relatorios.dart';
import '../utils/exportador_excel.dart';

final Provider<RelatorioRepository> relatorioRepositoryProvider = Provider<RelatorioRepository>(
  (Ref ref) => RelatorioRepository(ref.watch(dioProvider)),
);

/// Salva o .xlsx numa pasta temporária e abre o "compartilhar" do sistema.
/// Os testes trocam por um falso (sem arquivo nem plugin).
final Provider<ExportadorExcel> exportadorExcelProvider = Provider<ExportadorExcel>(
  (Ref ref) => const ExportadorExcel(),
);

/// Relatório de despesas com os filtros da pesquisa (GET /relatorios/despesas).
final relatorioDespesasProvider =
    FutureProvider.family<RelatorioDespesas, FiltroRelatorioDespesas>((Ref ref, FiltroRelatorioDespesas filtro) {
  return ref.watch(relatorioRepositoryProvider).despesas(filtro);
});

/// Inadimplentes do ano até o mês escolhido (GET /relatorios/inadimplentes).
/// autoDispose: sem ele o resultado ficava guardado até fechar o app, e a tela reaberta depois
/// de um pagamento ou estorno mostrava a lista antiga. Assim, abrir a tela sempre busca de novo.
final relatorioInadimplentesProvider =
    FutureProvider.autoDispose.family<RelatorioInadimplentes, FiltroInadimplentes>((Ref ref, FiltroInadimplentes filtro) {
  return ref.watch(relatorioRepositoryProvider).inadimplentes(filtro);
});
