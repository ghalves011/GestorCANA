import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/widgets/app_scaffold.dart';
import '../../../core/widgets/error_view.dart';
import '../../../core/widgets/loading_view.dart';
import '../../expenses/models/despesa.dart';
import '../../reports/providers/relatorio_providers.dart';
import '../../reports/widgets/botao_exportar_excel.dart';
import '../models/caixa.dart';
import '../providers/caixa_providers.dart';
import 'accountability_screen.dart';

/// Mesma tela do TelaCaixaView do desktop (RF20, RF21):
/// - no topo, o saldo em caixa acumulado desde o início (vermelho se negativo);
/// - o seletor de ano e o resumo mês a mês em cartões (entradas pelo mês de referência
///   da mensalidade, saídas pela data da despesa);
/// - embaixo, "Exportar Excel" (o resumo do ano em .xlsx, para compartilhar) e o botão
///   "Prestação de contas" (RF31).
class CashScreen extends ConsumerStatefulWidget {
  const CashScreen({super.key, this.agora});

  /// Só para os testes fixarem "hoje"; null = relógio do aparelho.
  final DateTime? agora;

  @override
  ConsumerState<CashScreen> createState() => _CashScreenState();
}

/// Cores do saldo: vermelho negativo, verde positivo, neutro zero.
const Color corSaldoNegativo = Color(0xFFC62828);
const Color corSaldoPositivo = Color(0xFF1B7F3B);

Color? corDoValor(int centavos) {
  if (centavos < 0) return corSaldoNegativo;
  if (centavos > 0) return corSaldoPositivo;
  return null;
}

class _CashScreenState extends ConsumerState<CashScreen> {
  static const int _anoMinimo = 2000;
  static const int _anoMaximo = 2100;

  late int _ano = hojeEmSaoPaulo(agora: widget.agora).year;

  Future<void> _atualizar() async {
    ref.invalidate(saldoCaixaProvider);
    ref.invalidate(resumoCaixaProvider(_ano));
    await Future.wait(<Future<Object>>[
      ref.read(saldoCaixaProvider.future),
      ref.read(resumoCaixaProvider(_ano).future),
    ]).catchError((Object _) => <Object>[]); // o erro aparece no próprio cartão
  }

  @override
  Widget build(BuildContext context) {
    return AppScaffold(
      title: 'Caixa',
      body: RefreshIndicator(
        onRefresh: _atualizar,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
          children: <Widget>[
            _CartaoSaldo(async: ref.watch(saldoCaixaProvider), onRetry: () => ref.invalidate(saldoCaixaProvider)),
            const SizedBox(height: 16),
            _seletorAno(context),
            const SizedBox(height: 8),
            ..._resumo(context, ref.watch(resumoCaixaProvider(_ano))),
          ],
        ),
      ),
      bottomBar: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: <Widget>[
              // O resumo do ano escolhido em .xlsx (montado na API), para compartilhar
              BotaoExportarExcel(baixar: () => ref.read(relatorioRepositoryProvider).excelCaixa(_ano)),
              const SizedBox(height: 8),
              SizedBox(
                height: 52,
                child: ElevatedButton.icon(
                  key: const Key('caixa-prestacao'),
                  icon: const Icon(Icons.campaign_outlined),
                  label: const Text('Prestação de contas'),
                  onPressed: () => Navigator.of(context).push(
                    MaterialPageRoute<void>(builder: (_) => AccountabilityScreen(agora: widget.agora)),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _seletorAno(BuildContext context) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: <Widget>[
        IconButton(
          key: const Key('caixa-ano-anterior'),
          tooltip: 'Ano anterior',
          icon: const Icon(Icons.chevron_left),
          onPressed: _ano > _anoMinimo ? () => setState(() => _ano--) : null,
        ),
        Text('$_ano', key: const Key('caixa-ano'), style: Theme.of(context).textTheme.titleLarge),
        IconButton(
          key: const Key('caixa-ano-seguinte'),
          tooltip: 'Ano seguinte',
          icon: const Icon(Icons.chevron_right),
          onPressed: _ano < _anoMaximo ? () => setState(() => _ano++) : null,
        ),
      ],
    );
  }

  List<Widget> _resumo(BuildContext context, AsyncValue<ResumoCaixa> async) {
    return async.when(
      loading: () => <Widget>[const SizedBox(height: 160, child: LoadingView())],
      error: (Object error, StackTrace _) => <Widget>[
        ErrorView(error: error, onRetry: () => ref.invalidate(resumoCaixaProvider(_ano))),
      ],
      data: (ResumoCaixa r) => <Widget>[
        Padding(
          padding: const EdgeInsets.only(bottom: 8),
          child: Text(
            'Saldo em 31/12/${r.ano - 1}: ${formatarSaldo(r.saldoAnteriorCentavos)}',
            textAlign: TextAlign.center,
          ),
        ),
        for (final MesCaixa m in r.meses) _CartaoMes(mes: m),
        _CartaoTotal(resumo: r),
        const SizedBox(height: 8),
        Text(
          'As entradas contam no mês de referência da mensalidade; as saídas, pela data da despesa. '
          'Saldo acumulado: desde o início, até o fim de cada mês.',
          style: Theme.of(context).textTheme.bodySmall,
          textAlign: TextAlign.center,
        ),
      ],
    );
  }
}

class _CartaoSaldo extends StatelessWidget {
  const _CartaoSaldo({required this.async, required this.onRetry});

  final AsyncValue<SaldoCaixa> async;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: async.when(
          loading: () => const SizedBox(height: 90, child: LoadingView()),
          error: (Object error, StackTrace _) => ErrorView(error: error, onRetry: onRetry),
          data: (SaldoCaixa s) => Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              Text('Saldo em caixa', style: Theme.of(context).textTheme.titleMedium),
              const SizedBox(height: 4),
              FittedBox(
                fit: BoxFit.scaleDown,
                alignment: Alignment.centerLeft,
                child: Text(
                  formatarSaldo(s.saldoCentavos),
                  key: const Key('caixa-saldo'),
                  style: TextStyle(
                    fontSize: 34,
                    fontWeight: FontWeight.bold,
                    color: corDoValor(s.saldoCentavos),
                  ),
                ),
              ),
              if (s.negativo)
                const Text(
                  'Saldo negativo: as despesas passaram das entradas.',
                  style: TextStyle(color: corSaldoNegativo),
                ),
              const SizedBox(height: 6),
              Text('Entradas ${formatarSaldo(s.entradasCentavos)} · Saídas ${formatarSaldo(s.saidasCentavos)}'),
              Text('(desde o início)', style: Theme.of(context).textTheme.bodySmall),
            ],
          ),
        ),
      ),
    );
  }
}

/// Um mês: nome e saldo do mês no título; entradas, saídas e acumulado embaixo.
class _CartaoMes extends StatelessWidget {
  const _CartaoMes({required this.mes});

  final MesCaixa mes;

  @override
  Widget build(BuildContext context) {
    final TextStyle? pequeno = Theme.of(context).textTheme.bodyMedium;
    return Card(
      key: Key('caixa-mes-${mes.mes}'),
      margin: const EdgeInsets.symmetric(vertical: 4),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: <Widget>[
            Row(
              children: <Widget>[
                Expanded(child: Text(mes.nomeMes, style: Theme.of(context).textTheme.titleMedium)),
                Text(
                  formatarSaldo(mes.saldoMesCentavos),
                  style: TextStyle(fontWeight: FontWeight.bold, color: corDoValor(mes.saldoMesCentavos)),
                ),
              ],
            ),
            const SizedBox(height: 4),
            Wrap(
              spacing: 12,
              runSpacing: 2,
              children: <Widget>[
                Text('Entradas ${formatarSaldo(mes.entradasCentavos)}', style: pequeno),
                Text('Saídas ${formatarSaldo(mes.saidasCentavos)}', style: pequeno),
              ],
            ),
            Text.rich(
              TextSpan(
                text: 'Acumulado: ',
                style: pequeno,
                children: <InlineSpan>[
                  TextSpan(
                    text: formatarSaldo(mes.saldoAcumuladoCentavos),
                    style: TextStyle(
                      fontWeight: FontWeight.w600,
                      color: mes.saldoAcumuladoCentavos < 0 ? corSaldoNegativo : null,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _CartaoTotal extends StatelessWidget {
  const _CartaoTotal({required this.resumo});

  final ResumoCaixa resumo;

  @override
  Widget build(BuildContext context) {
    final ResumoCaixa r = resumo;
    return Card(
      key: const Key('caixa-total'),
      color: Theme.of(context).colorScheme.secondaryContainer,
      margin: const EdgeInsets.only(top: 8),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: <Widget>[
            Row(
              children: <Widget>[
                Expanded(
                  child: Text('Total ${r.ano}',
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                ),
                Text(
                  formatarSaldo(r.saldoAnoCentavos),
                  style: TextStyle(fontWeight: FontWeight.bold, color: corDoValor(r.saldoAnoCentavos)),
                ),
              ],
            ),
            const SizedBox(height: 4),
            Text('Entradas ${formatarSaldo(r.totalEntradasCentavos)} · Saídas ${formatarSaldo(r.totalSaidasCentavos)}'),
            Text(
              'Saldo em 31/12/${r.ano}: ${formatarSaldo(r.saldoFinalCentavos)}',
              style: TextStyle(
                fontWeight: FontWeight.w600,
                color: r.saldoFinalCentavos < 0 ? corSaldoNegativo : null,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
