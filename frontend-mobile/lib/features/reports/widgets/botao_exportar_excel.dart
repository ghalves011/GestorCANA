import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/widgets/confirm_dialog.dart';
import '../data/relatorio_repository.dart';
import '../providers/relatorio_providers.dart';

/// Botão "Exportar Excel": baixa o .xlsx da API (com a chave) e abre o compartilhar.
/// Enquanto baixa, mostra um indicador no lugar do ícone e fica desligado.
/// [baixar] nulo = botão desligado (ex.: o relatório ainda não carregou ou deu erro).
class BotaoExportarExcel extends ConsumerStatefulWidget {
  const BotaoExportarExcel({super.key, required this.baixar});

  final Future<ArquivoBaixado> Function()? baixar;

  @override
  ConsumerState<BotaoExportarExcel> createState() => _BotaoExportarExcelState();
}

class _BotaoExportarExcelState extends ConsumerState<BotaoExportarExcel> {
  bool _baixando = false;

  Future<void> _exportar() async {
    setState(() => _baixando = true);
    Object? erro;
    try {
      final ArquivoBaixado arquivo = await widget.baixar!();
      await ref.read(exportadorExcelProvider).compartilhar(arquivo);
    } catch (e) {
      erro = e;
    }
    if (!mounted) return;
    // O botão volta ao normal antes do aviso (sem o indicador girando atrás dele)
    setState(() => _baixando = false);
    if (erro != null) {
      await showMessageDialog(
        context,
        title: 'Exportar Excel',
        message: 'Não foi possível gerar a planilha: ${erro is ApiException ? erro.message : erro}',
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    return OutlinedButton.icon(
      key: const Key('exportar-excel'),
      onPressed: widget.baixar == null || _baixando ? null : _exportar,
      icon: _baixando
          ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
          : const Icon(Icons.table_view_outlined),
      label: const Text('Exportar Excel'),
    );
  }
}
