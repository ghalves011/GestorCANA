import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../core/widgets/app_scaffold.dart';

/// Mirrors TelaMenuFinanceiroView: submenu financeiro (mesmo padrão do
/// MatchesMenuScreen). Contribuições (tela que já existia) e Despesas.
/// O Caixa (saldo) entra num próximo cartão, como terceiro botão desta coluna.
class FinanceMenuScreen extends StatelessWidget {
  const FinanceMenuScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return AppScaffold(
      title: 'Financeiro',
      body: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 480),
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: <Widget>[
                SizedBox(
                  width: double.infinity,
                  height: 64,
                  child: ElevatedButton.icon(
                    onPressed: () => context.push('/contribuicoes'),
                    icon: const Icon(Icons.payments_outlined),
                    label: const Text('CONTRIBUIÇÕES'),
                  ),
                ),
                const SizedBox(height: 16),
                SizedBox(
                  width: double.infinity,
                  height: 64,
                  child: ElevatedButton.icon(
                    onPressed: () => context.push('/despesas'),
                    icon: const Icon(Icons.receipt_long_outlined),
                    label: const Text('DESPESAS'),
                  ),
                ),
                // CAIXA: próximo cartão (SizedBox(height: 16) + botão de 64).
              ],
            ),
          ),
        ),
      ),
    );
  }
}
