import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:gestorcana_mobile/core/network/api_exception.dart';
import 'package:gestorcana_mobile/features/expenses/models/despesa.dart';
import 'package:gestorcana_mobile/features/reports/data/relatorio_repository.dart';
import 'package:gestorcana_mobile/features/reports/models/relatorios.dart';
import 'package:gestorcana_mobile/features/reports/utils/exportador_excel.dart';

/// Relatórios sem rede: responde como a API e guarda os filtros que a tela pediu.
class RelatorioRepositoryFalso extends RelatorioRepository {
  RelatorioRepositoryFalso({
    List<Despesa> Function()? despesasGravadas,
    this.inadimplentesNoAno = const <Inadimplente>[],
  })  : _despesasGravadas = despesasGravadas ?? (() => const <Despesa>[]),
        super(Dio());

  /// As despesas "no banco" (a lista da API, em ordem cronológica).
  final List<Despesa> Function() _despesasGravadas;

  /// Pode ser trocada no meio do teste, como se o banco tivesse mudado.
  List<Inadimplente> inadimplentesNoAno;

  final List<FiltroRelatorioDespesas> filtrosDespesas = <FiltroRelatorioDespesas>[];
  final List<FiltroInadimplentes> filtrosInadimplentes = <FiltroInadimplentes>[];

  /// Cada download pedido: "despesas Despesas_2026-12.xlsx", "caixa 2026"...
  final List<String> downloads = <String>[];
  ApiException? erroNoDownload;

  @override
  Future<RelatorioDespesas> despesas(FiltroRelatorioDespesas filtro) async {
    filtrosDespesas.add(filtro);
    // O tipo é filtrado na API; as somas também
    final List<Despesa> lista = _despesasGravadas()
        .where((Despesa d) => filtro.tipo == null || d.tipo == filtro.tipo)
        .toList()
      ..sort((Despesa a, Despesa b) => a.data.compareTo(b.data));
    final Map<String, SubtotalTipoDespesa> porTipo = <String, SubtotalTipoDespesa>{};
    for (final Despesa d in lista) {
      final SubtotalTipoDespesa? s = porTipo[d.tipo];
      porTipo[d.tipo] = SubtotalTipoDespesa(
        tipo: d.tipo,
        tipoRotulo: d.tipoRotulo ?? d.tipo,
        quantidade: (s?.quantidade ?? 0) + 1,
        totalCentavos: (s?.totalCentavos ?? 0) + d.totalCentavos,
      );
    }
    final List<SubtotalTipoDespesa> subtotais = porTipo.values.toList()
      ..sort((SubtotalTipoDespesa a, SubtotalTipoDespesa b) => b.totalCentavos.compareTo(a.totalCentavos));
    return RelatorioDespesas(
      descricao: 'Dezembro/2026',
      despesas: lista,
      subtotais: subtotais,
      quantidade: lista.length,
      totalCentavos: lista.fold<int>(0, (int soma, Despesa d) => soma + d.totalCentavos),
    );
  }

  @override
  Future<RelatorioInadimplentes> inadimplentes(FiltroInadimplentes filtro) async {
    filtrosInadimplentes.add(filtro);
    const List<String> meses = <String>[
      'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', //
      'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
    ];
    return RelatorioInadimplentes(
      ano: filtro.ano,
      ateMes: filtro.ateMes,
      referencia: '${meses[filtro.ateMes - 1]}/${filtro.ano}',
      inadimplentes: inadimplentesNoAno,
      quantidade: inadimplentesNoAno.length,
      totalDevidoCentavos: inadimplentesNoAno.fold<int>(0, (int s, Inadimplente i) => s + i.totalDevidoCentavos),
    );
  }

  @override
  Future<ArquivoBaixado> excelDespesas(FiltroRelatorioDespesas filtro) => _baixar('despesas', filtro.nomeExcel);

  @override
  Future<ArquivoBaixado> excelInadimplentes(FiltroInadimplentes filtro) =>
      _baixar('inadimplentes', filtro.nomeExcel);

  @override
  Future<ArquivoBaixado> excelCaixa(int ano) => _baixar('caixa', 'Caixa_$ano.xlsx');

  Future<ArquivoBaixado> _baixar(String relatorio, String nome) async {
    downloads.add('$relatorio $nome');
    if (erroNoDownload != null) throw erroNoDownload!;
    return ArquivoBaixado(bytes: Uint8List.fromList(<int>[0x50, 0x4B, 3, 4]), nome: nome);
  }
}

/// Exportador sem arquivo nem plugin: só guarda o nome do que seria compartilhado.
class ExportadorExcelFalso extends ExportadorExcel {
  ExportadorExcelFalso();

  final List<String> compartilhados = <String>[];

  @override
  Future<void> compartilhar(ArquivoBaixado arquivo) async => compartilhados.add(arquivo.nome);
}
