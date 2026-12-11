import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/widgets/empty_state.dart';
import '../../../core/widgets/error_view.dart';
import '../../../core/widgets/loading_view.dart';
import '../models/temporada.dart';
import '../providers/season_provider.dart';

/// Filtro de temporada no topo da tela (RF03), com a lista da API e a vigente como padrão.
/// O conteúdo é montado pelo [builder] com a temporada escolhida.
///
/// Nas telas esportivas, temporada encerrada mostra o aviso de somente leitura (RN02).
/// Contribuições usa [financeiro]: sem o aviso (pagamento de ano encerrado continua
/// liberado) e com o ano seguinte à vigente, para gerar o lote antes da virada.
class FiltroTemporada extends ConsumerWidget {
  const FiltroTemporada({super.key, required this.builder, this.financeiro = false});

  final Widget Function(BuildContext context, Temporada temporada) builder;
  final bool financeiro;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final AsyncValue<List<Temporada>> async = ref.watch(temporadasProvider);
    final int? anoEscolhido = ref.watch(anoEscolhidoProvider);

    return async.when(
      loading: () => const LoadingView(),
      error: (Object error, StackTrace stackTrace) =>
          ErrorView(error: error, onRetry: () => ref.invalidate(temporadasProvider)),
      data: (List<Temporada> daApi) {
        final List<Temporada> opcoes = financeiro ? comAnoSeguinte(daApi) : daApi;
        final Temporada? selecionada = temporadaSelecionada(opcoes, anoEscolhido);
        if (selecionada == null) {
          return const EmptyState(message: 'Nenhuma temporada cadastrada.');
        }
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: <Widget>[
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
              child: Row(
                children: <Widget>[
                  const Text('Temporada:'),
                  const SizedBox(width: 12),
                  Expanded(
                    child: DropdownButton<int>(
                      key: const Key('filtro-temporada'),
                      isExpanded: true,
                      value: selecionada.ano,
                      items: opcoes
                          .map((Temporada t) => DropdownMenuItem<int>(value: t.ano, child: Text(t.rotulo)))
                          .toList(),
                      onChanged: (int? ano) => ref.read(anoEscolhidoProvider.notifier).state = ano,
                    ),
                  ),
                ],
              ),
            ),
            if (!financeiro && selecionada.encerrada)
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 4),
                child: Row(
                  children: <Widget>[
                    const Icon(Icons.lock_outline, size: 16, color: Color(0xFF8A4B00)),
                    const SizedBox(width: 6),
                    Expanded(
                      child: Text(
                        'Temporada ${selecionada.ano} encerrada — somente leitura',
                        style: const TextStyle(color: Color(0xFF8A4B00), fontStyle: FontStyle.italic),
                      ),
                    ),
                  ],
                ),
              ),
            Expanded(child: builder(context, selecionada)),
          ],
        );
      },
    );
  }
}
