import 'package:flutter/material.dart';

import '../../../core/utils/date_format_utils.dart';
import '../models/despesa.dart';
import '../models/dinheiro.dart';

/// Item da pesquisa de despesas: data, nome, tipo e total.
class DespesaTile extends StatelessWidget {
  const DespesaTile({super.key, required this.despesa, required this.onTap});

  final Despesa despesa;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      title: Text(despesa.nome, maxLines: 1, overflow: TextOverflow.ellipsis),
      subtitle: Text(
        '${DateFormatUtils.paraUsuario(despesa.data)} · ${despesa.tipoExibir} · ${despesa.quantidade} un.',
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
      ),
      trailing: Text(
        Dinheiro.formatar(despesa.totalCentavos),
        style: Theme.of(context).textTheme.titleSmall?.copyWith(fontWeight: FontWeight.bold),
      ),
      onTap: onTap,
    );
  }
}

/// Rodapé da pesquisa com o total do que está filtrado e, se houver, uma ação embaixo
/// (o "Exportar Excel").
class TotalDespesasRodape extends StatelessWidget {
  const TotalDespesasRodape({super.key, required this.totalCentavos, required this.quantidade, this.acao});

  final int totalCentavos;
  final int quantidade;
  final Widget? acao;

  @override
  Widget build(BuildContext context) {
    final String descricao = quantidade == 0
        ? 'Nenhuma despesa'
        : quantidade == 1
            ? '1 despesa'
            : '$quantidade despesas';
    return Material(
      elevation: 4,
      color: Theme.of(context).colorScheme.surface,
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: <Widget>[
              Row(
                children: <Widget>[
                  Expanded(
                    child: Text('Total do filtro ($descricao)', style: Theme.of(context).textTheme.bodyMedium),
                  ),
                  Text(
                    Dinheiro.formatar(totalCentavos),
                    key: const Key('total-filtro'),
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold),
                  ),
                ],
              ),
              if (acao != null) ...<Widget>[const SizedBox(height: 8), acao!],
            ],
          ),
        ),
      ),
    );
  }
}
