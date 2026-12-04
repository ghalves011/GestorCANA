import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../core/widgets/app_scaffold.dart';

/// Mirrors TelaMenuFinanceiroView: submenu financeiro (mesmo padrão do
/// MatchesMenuScreen): Contribuições, Despesas e Caixa (saldo, resumo e prestação de contas).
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
                const SizedBox(height: 16),
                SizedBox(
                  width: double.infinity,
                  height: 64,
                  child: ElevatedButton.icon(
                    onPressed: () => context.push('/caixa'),
                    icon: const Icon(Icons.account_balance_wallet_outlined),
                    label: const Text('CAIXA'),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
