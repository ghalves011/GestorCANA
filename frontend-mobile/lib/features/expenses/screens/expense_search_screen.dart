import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/widgets/empty_state.dart';
import '../../../core/widgets/error_view.dart';
import '../../../core/widgets/loading_view.dart';
import '../models/despesa.dart';
import '../models/tipo_despesa.dart';
import '../providers/despesa_providers.dart';
import '../widgets/despesa_tile.dart';

const List<String> kMeses = <String>[
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', //
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
];

/// Pesquisa de despesas (mesmo papel do PlayerSearchScreen / DialogBuscaDespesaView).
///
/// Filtros de mês/ano (abre no mês atual) e de tipo; puxar para baixo atualiza.
/// Tocar num item devolve o id para o formulário abrir a despesa para editar.
///
/// Preparada para os relatórios de despesas (RF17-RF19, próximo cartão): eles
/// entram como ações da AppBar ou acima do rodapé, reaproveitando [_periodo],
/// [_tipoFiltro] e a lista filtrada.
class ExpenseSearchScreen extends ConsumerStatefulWidget {
  const ExpenseSearchScreen({super.key});

  @override
  ConsumerState<ExpenseSearchScreen> createState() => _ExpenseSearchScreenState();
}

class _ExpenseSearchScreenState extends ConsumerState<ExpenseSearchScreen> {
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

  PeriodoDespesa get _periodo => PeriodoDespesa(ano: _ano, mes: _mes);

  List<Despesa> _filtrar(List<Despesa> despesas) {
    if (_tipoFiltro == null) return despesas;
    return despesas.where((Despesa d) => d.tipo == _tipoFiltro).toList();
  }

  @override
  Widget build(BuildContext context) {
    final AsyncValue<List<Despesa>> async = ref.watch(despesasDoPeriodoProvider(_periodo));
    final List<TipoDespesa> tipos = ref.watch(tiposDespesaProvider).valueOrNull ?? const <TipoDespesa>[];
    final List<Despesa> filtradas = _filtrar(async.valueOrNull ?? const <Despesa>[]);
    final int totalCentavos = filtradas.fold<int>(0, (int soma, Despesa d) => soma + d.totalCentavos);
    final int anoAtual = hojeEmSaoPaulo().year;

    return Scaffold(
      appBar: AppBar(title: const Text('Pesquisar Despesas')),
      body: Column(
        children: <Widget>[
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 12, 12, 4),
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
                    onChanged: (int? v) => setState(() => _mes = v ?? _mes),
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
                    onChanged: (int? v) => setState(() => _ano = v ?? _ano),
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
              onRefresh: () => ref.refresh(despesasDoPeriodoProvider(_periodo).future),
              child: async.when(
                loading: () => const LoadingView(),
                error: (Object error, StackTrace stackTrace) => _rolavel(
                  ErrorView(error: error, onRetry: () => ref.invalidate(despesasDoPeriodoProvider(_periodo))),
                ),
                data: (_) {
                  if (filtradas.isEmpty) {
                    return _rolavel(const EmptyState(message: 'Nenhuma despesa neste filtro.'));
                  }
                  return ListView.separated(
                    physics: const AlwaysScrollableScrollPhysics(),
                    itemCount: filtradas.length,
                    separatorBuilder: (_, __) => const Divider(height: 1),
                    itemBuilder: (BuildContext context, int index) {
                      final Despesa d = filtradas[index];
                      return DespesaTile(despesa: d, onTap: () => Navigator.of(context).pop(d.id));
                    },
                  );
                },
              ),
            ),
          ),
        ],
      ),
      bottomNavigationBar: TotalDespesasRodape(totalCentavos: totalCentavos, quantidade: filtradas.length),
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
