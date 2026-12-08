import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/widgets/empty_state.dart';
import '../../../core/widgets/error_view.dart';
import '../../../core/widgets/loading_view.dart';
import '../../reports/models/relatorios.dart';
import '../../reports/providers/relatorio_providers.dart';
import '../../reports/widgets/botao_exportar_excel.dart';
import '../models/despesa.dart';
import '../models/dinheiro.dart';
import '../models/tipo_despesa.dart';
import '../providers/despesa_providers.dart';
import '../widgets/despesa_tile.dart';

const List<String> kMeses = <String>[
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', //
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
];

/// Pesquisa e relatório de despesas (mesmo papel do DialogBuscaDespesaView; RF17, RF18, RF19).
///
/// Filtros: período (mês, ano inteiro ou geral), mês/ano (abre no mês atual) e tipo; puxar
/// para baixo atualiza. Os dados vêm de GET /relatorios/despesas (exige a chave): a lista,
/// o subtotal por tipo e o total, somados na API. A API devolve em ordem cronológica (a do
/// Excel); a tela mostra da mais recente para a mais antiga.
/// Tocar num item devolve o id para o formulário abrir a despesa para editar.
/// "Exportar Excel" baixa o .xlsx com os mesmos filtros e abre o compartilhar.
class ExpenseSearchScreen extends ConsumerStatefulWidget {
  const ExpenseSearchScreen({super.key});

  @override
  ConsumerState<ExpenseSearchScreen> createState() => _ExpenseSearchScreenState();
}

class _ExpenseSearchScreenState extends ConsumerState<ExpenseSearchScreen> {
  PeriodoRelatorio _periodo = PeriodoRelatorio.mes;
  late int _ano;
  late int _mes;
  String? _tipoFiltro; // null = todos os tipos

  @override
  void initState() {
    super.initState();
    final DateTime hoje = hojeEmSaoPaulo();
    _ano = hoje.year;
    _mes = hoje.month;
  }

  /// Ano e mês só entram quando o período usa cada um (o cache não muda à toa).
  FiltroRelatorioDespesas get _filtro => FiltroRelatorioDespesas(
        periodo: _periodo,
        ano: _periodo == PeriodoRelatorio.geral ? 0 : _ano,
        mes: _periodo == PeriodoRelatorio.mes ? _mes : 0,
        tipo: _tipoFiltro,
      );

  @override
  Widget build(BuildContext context) {
    final FiltroRelatorioDespesas filtro = _filtro;
    final AsyncValue<RelatorioDespesas> async = ref.watch(relatorioDespesasProvider(filtro));
    final RelatorioDespesas? relatorio = async.valueOrNull;
    final List<TipoDespesa> tipos = ref.watch(tiposDespesaProvider).valueOrNull ?? const <TipoDespesa>[];
    final int anoAtual = hojeEmSaoPaulo().year;

    return Scaffold(
      appBar: AppBar(title: const Text('Pesquisar Despesas')),
      body: Column(
        children: <Widget>[
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 12, 12, 4),
            child: SizedBox(
              width: double.infinity,
              child: SegmentedButton<PeriodoRelatorio>(
                key: const Key('filtro-periodo'),
                showSelectedIcon: false,
                style: const ButtonStyle(visualDensity: VisualDensity.compact),
                segments: <ButtonSegment<PeriodoRelatorio>>[
                  for (final PeriodoRelatorio p in PeriodoRelatorio.values)
                    ButtonSegment<PeriodoRelatorio>(
                      value: p,
                      label: Text(p == PeriodoRelatorio.geral ? 'Geral' : p.rotulo, softWrap: false),
                    ),
                ],
                selected: <PeriodoRelatorio>{_periodo},
                onSelectionChanged: (Set<PeriodoRelatorio> s) => setState(() => _periodo = s.first),
              ),
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 8, 12, 4),
            child: Row(
              children: <Widget>[
                Expanded(
                  flex: 3,
                  child: DropdownButtonFormField<int>(
                    initialValue: _mes,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Mês'),
                    items: <DropdownMenuItem<int>>[
                      for (int m = 1; m <= 12; m++) DropdownMenuItem<int>(value: m, child: Text(kMeses[m - 1])),
                    ],
                    // O mês só vale no período "Mês"
                    onChanged: _periodo == PeriodoRelatorio.mes ? (int? v) => setState(() => _mes = v ?? _mes) : null,
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  flex: 2,
                  child: DropdownButtonFormField<int>(
                    initialValue: _ano,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Ano'),
                    items: <DropdownMenuItem<int>>[
                      for (int a = anoAtual; a >= anoAtual - 10; a--)
                        DropdownMenuItem<int>(value: a, child: Text('$a')),
                    ],
                    // O ano vale no "Mês" e no "Ano inteiro"
                    onChanged:
                        _periodo == PeriodoRelatorio.geral ? null : (int? v) => setState(() => _ano = v ?? _ano),
                  ),
                ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
            child: DropdownButtonFormField<String?>(
              initialValue: _tipoFiltro,
              isExpanded: true,
              decoration: const InputDecoration(labelText: 'Tipo'),
              items: <DropdownMenuItem<String?>>[
                const DropdownMenuItem<String?>(value: null, child: Text('Todos os tipos')),
                ...tipos.map((TipoDespesa t) => DropdownMenuItem<String?>(value: t.valor, child: Text(t.rotulo))),
              ],
              onChanged: (String? v) => setState(() => _tipoFiltro = v),
            ),
          ),
          Expanded(
            child: RefreshIndicator(
              onRefresh: () => ref.refresh(relatorioDespesasProvider(filtro).future),
              child: async.when(
                loading: () => const LoadingView(),
                error: (Object error, StackTrace stackTrace) => _rolavel(
                  ErrorView(error: error, onRetry: () => ref.invalidate(relatorioDespesasProvider(filtro))),
                ),
                data: (RelatorioDespesas r) {
                  if (r.despesas.isEmpty) {
                    return _rolavel(const EmptyState(message: 'Nenhuma despesa neste filtro.'));
                  }
                  final List<Despesa> lista = r.maisRecentesPrimeiro;
                  // Primeiro item: o subtotal por tipo; depois as despesas
                  return ListView.separated(
                    physics: const AlwaysScrollableScrollPhysics(),
                    itemCount: lista.length + 1,
                    separatorBuilder: (_, int index) => index == 0 ? const SizedBox.shrink() : const Divider(height: 1),
                    itemBuilder: (BuildContext context, int index) {
                      if (index == 0) return _SubtotaisPorTipo(subtotais: r.subtotais);
                      final Despesa d = lista[index - 1];
                      return DespesaTile(despesa: d, onTap: () => Navigator.of(context).pop(d.id));
                    },
                  );
                },
              ),
            ),
          ),
        ],
      ),
      bottomNavigationBar: TotalDespesasRodape(
        totalCentavos: relatorio?.totalCentavos ?? 0,
        quantidade: relatorio?.quantidade ?? 0,
        acao: BotaoExportarExcel(
          baixar: relatorio == null ? null : () => ref.read(relatorioRepositoryProvider).excelDespesas(filtro),
        ),
      ),
    );
  }

  /// Envolve vazio/erro numa lista rolável, para o "puxar para baixo" funcionar também neles.
  Widget _rolavel(Widget filho) {
    return LayoutBuilder(
      builder: (BuildContext context, BoxConstraints constraints) => ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        children: <Widget>[SizedBox(height: constraints.maxHeight, child: filho)],
      ),
    );
  }
}

/// Subtotal por tipo (RF18), do maior para o menor: "Manutenção do campo (2)  R$ 1.060,00".
/// Começa aberto; tocar no título recolhe, para sobrar espaço para a lista.
class _SubtotaisPorTipo extends StatelessWidget {
  const _SubtotaisPorTipo({required this.subtotais});

  final List<SubtotalTipoDespesa> subtotais;

  @override
  Widget build(BuildContext context) {
    final TextTheme texto = Theme.of(context).textTheme;
    return Card(
      key: const Key('subtotais-por-tipo'),
      margin: const EdgeInsets.fromLTRB(12, 4, 12, 8),
      child: ExpansionTile(
        initiallyExpanded: true,
        title: Text('Subtotal por tipo', style: texto.titleSmall?.copyWith(fontWeight: FontWeight.bold)),
        childrenPadding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
        children: <Widget>[
          for (final SubtotalTipoDespesa s in subtotais)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 3),
              child: Row(
                children: <Widget>[
                  Expanded(child: Text('${s.tipoRotulo} (${s.quantidade})', style: texto.bodyMedium)),
                  const SizedBox(width: 8),
                  Text(
                    Dinheiro.formatar(s.totalCentavos),
                    key: ValueKey<String>('subtotal-${s.tipo}'),
                    style: texto.bodyMedium?.copyWith(fontWeight: FontWeight.w600),
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }
}
