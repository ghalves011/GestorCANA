import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/utils/whatsapp_utils.dart';
import '../../../core/widgets/app_scaffold.dart';
import '../../../core/widgets/confirm_dialog.dart';
import '../../../core/widgets/empty_state.dart';
import '../../../core/widgets/error_view.dart';
import '../../../core/widgets/loading_view.dart';
import '../../cash/models/caixa.dart';
import '../../expenses/models/dinheiro.dart';
import '../../reports/data/relatorio_repository.dart';
import '../../reports/models/relatorios.dart';
import '../../reports/providers/relatorio_providers.dart';
import '../../reports/widgets/botao_exportar_excel.dart';

/// Valor devido em vermelho (o mesmo do saldo negativo no Caixa).
const Color _corDivida = Color(0xFFC62828);

/// Abre a conversa no WhatsApp; devolve false se nenhum app abriu o link.
typedef AbrirWhatsApp = Future<bool> Function(String telefone);

Future<bool> _abrirWhatsAppPadrao(String telefone) => WhatsAppUtils.enviarMensagem('', telefone: telefone);

/// Relatório de inadimplentes (mesmo do DialogInadimplentesView do desktop), aberto pelo
/// botão "Inadimplentes" da tela de Contribuições: quem deve, quais meses e quanto.
///
/// - Filtros: o ano e "até o mês". Abre no último mês já vencido: a mensalidade vence no
///   dia 10 (RN18), então no dia 08/12 é novembro e no dia 11/12 já é dezembro.
///   Só aparecem meses vencidos.
/// - D.M, desconto de 100%, goleiros, avulsos, inativos e os meses anteriores à admissão
///   do jogador ficam de fora (decidido na API).
/// - Busca os dados sempre que abre; "Atualizar" (ou puxar para baixo) busca de novo.
/// - Tocar no telefone abre a conversa do jogador no WhatsApp (wa.me com o 55).
/// - "Exportar Excel" baixa a mesma lista em .xlsx e abre o compartilhar.
class InadimplentesScreen extends ConsumerStatefulWidget {
  const InadimplentesScreen({super.key, this.agora, this.abrirWhatsApp = _abrirWhatsAppPadrao});

  /// Só para os testes fixarem "hoje"; null = relógio do aparelho.
  final DateTime? agora;

  final AbrirWhatsApp abrirWhatsApp;

  @override
  ConsumerState<InadimplentesScreen> createState() => _InadimplentesScreenState();
}

class _InadimplentesScreenState extends ConsumerState<InadimplentesScreen> {
  static const int _anosNaLista = 10;

  late final ({int ano, int mes}) _ultimoVencido = ultimoMesVencido(agora: widget.agora);
  late int _ano = _ultimoVencido.ano;
  late int _ateMes = _ultimoVencido.mes;

  FiltroInadimplentes get _filtro => FiltroInadimplentes(ano: _ano, ateMes: _ateMes);

  /// Último mês que pode ser escolhido no ano (só meses vencidos).
  int _limiteDoAno(int ano) => ano == _ultimoVencido.ano ? _ultimoVencido.mes : 12;

  void _trocarAno(int ano) {
    setState(() {
      _ano = ano;
      final int limite = _limiteDoAno(ano);
      if (_ateMes > limite) _ateMes = limite;
    });
  }

  Future<void> _abrirWhatsApp(String telefone) async {
    final bool abriu = await widget.abrirWhatsApp(telefone);
    if (!abriu && mounted) {
      await showMessageDialog(context,
          title: 'WhatsApp', message: 'Não foi possível abrir o WhatsApp para $telefone.');
    }
  }

  @override
  Widget build(BuildContext context) {
    final FiltroInadimplentes filtro = _filtro;
    final AsyncValue<RelatorioInadimplentes> async = ref.watch(relatorioInadimplentesProvider(filtro));
    // Se a atualização falhar, o rodapé não fica com o total antigo
    final RelatorioInadimplentes? relatorio = async.hasError ? null : async.valueOrNull;

    return AppScaffold(
      title: 'Inadimplentes',
      body: Column(
        children: <Widget>[
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 12, 12, 4),
            child: Row(
              children: <Widget>[
                Expanded(
                  flex: 2,
                  child: DropdownButtonFormField<int>(
                    key: const Key('inadimplentes-ano'),
                    initialValue: _ano,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Ano'),
                    items: <DropdownMenuItem<int>>[
                      for (int a = _ultimoVencido.ano; a > _ultimoVencido.ano - _anosNaLista; a--)
                        DropdownMenuItem<int>(value: a, child: Text('$a')),
                    ],
                    onChanged: (int? v) => _trocarAno(v ?? _ano),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  flex: 3,
                  child: DropdownButtonFormField<int>(
                    // A lista de meses muda com o ano: a chave recria o campo com o mês certo
                    key: ValueKey<String>('inadimplentes-mes-$_ano'),
                    initialValue: _ateMes,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Até o mês'),
                    items: <DropdownMenuItem<int>>[
                      for (int m = 1; m <= _limiteDoAno(_ano); m++)
                        DropdownMenuItem<int>(value: m, child: Text(nomesDosMeses[m - 1])),
                    ],
                    onChanged: (int? v) => setState(() => _ateMes = v ?? _ateMes),
                  ),
                ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 8, 4),
            child: Row(
              children: <Widget>[
                Expanded(
                  child: Text(
                    'Só meses vencidos: a mensalidade vence no dia $kDiaVencimento.',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ),
                TextButton.icon(
                  key: const Key('inadimplentes-atualizar'),
                  // Desligado enquanto busca
                  onPressed:
                      async.isLoading ? null : () => ref.invalidate(relatorioInadimplentesProvider(filtro)),
                  icon: const Icon(Icons.refresh, size: 18),
                  label: const Text('Atualizar'),
                ),
              ],
            ),
          ),
          Expanded(
            child: RefreshIndicator(
              onRefresh: () => ref.refresh(relatorioInadimplentesProvider(filtro).future),
              child: async.when(
                loading: () => const LoadingView(),
                error: (Object error, StackTrace stackTrace) => _rolavel(
                  ErrorView(error: error, onRetry: () => ref.invalidate(relatorioInadimplentesProvider(filtro))),
                ),
                data: (RelatorioInadimplentes r) {
                  if (r.inadimplentes.isEmpty) {
                    return _rolavel(EmptyState(message: 'Nenhum inadimplente até ${r.referencia}.'));
                  }
                  return ListView.separated(
                    physics: const AlwaysScrollableScrollPhysics(),
                    itemCount: r.inadimplentes.length,
                    separatorBuilder: (_, __) => const Divider(height: 1),
                    itemBuilder: (BuildContext context, int index) =>
                        _ItemInadimplente(inadimplente: r.inadimplentes[index], onTelefone: _abrirWhatsApp),
                  );
                },
              ),
            ),
          ),
        ],
      ),
      bottomBar: _Rodape(
        relatorio: relatorio,
        baixar: relatorio == null ? null : () => ref.read(relatorioRepositoryProvider).excelInadimplentes(filtro),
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

/// Um inadimplente: apelido e total na primeira linha; nome, telefone e os meses embaixo.
class _ItemInadimplente extends StatelessWidget {
  const _ItemInadimplente({required this.inadimplente, required this.onTelefone});

  final Inadimplente inadimplente;
  final ValueChanged<String> onTelefone;

  @override
  Widget build(BuildContext context) {
    final Inadimplente i = inadimplente;
    final TextTheme texto = Theme.of(context).textTheme;
    final bool temApelido = i.apelido != null && i.apelido!.trim().isNotEmpty;
    final String meses = '${i.mesesAbreviados}  ·  ${i.quantidadeMeses} ${i.quantidadeMeses == 1 ? 'mês' : 'meses'}';

    return Padding(
      key: ValueKey<String>('inadimplente-${i.jogadorId}'),
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Row(
            children: <Widget>[
              Expanded(
                child: Text(
                  i.apelidoOuNome,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: texto.titleSmall?.copyWith(fontWeight: FontWeight.bold),
                ),
              ),
              const SizedBox(width: 8),
              Text(
                Dinheiro.formatar(i.totalDevidoCentavos),
                key: ValueKey<String>('total-${i.jogadorId}'),
                style: texto.titleSmall?.copyWith(fontWeight: FontWeight.bold, color: _corDivida),
              ),
            ],
          ),
          if (temApelido)
            Text(i.nome, maxLines: 1, overflow: TextOverflow.ellipsis, style: texto.bodySmall),
          const SizedBox(height: 4),
          // Os 12 meses não cabem numa linha num celular pequeno: aqui pode quebrar
          Text(meses, style: texto.bodyMedium),
          if (i.telefone != null)
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton.icon(
                key: ValueKey<String>('telefone-${i.jogadorId}'),
                style: TextButton.styleFrom(
                  padding: const EdgeInsets.symmetric(horizontal: 4),
                  visualDensity: VisualDensity.compact,
                ),
                onPressed: () => onTelefone(i.telefone!),
                icon: const Icon(Icons.chat_outlined, size: 18),
                label: Text(i.telefone!),
              ),
            ),
        ],
      ),
    );
  }
}

/// Rodapé: quantos inadimplentes, o total devido e o "Exportar Excel".
class _Rodape extends StatelessWidget {
  const _Rodape({required this.relatorio, required this.baixar});

  final RelatorioInadimplentes? relatorio;
  final Future<ArquivoBaixado> Function()? baixar;

  @override
  Widget build(BuildContext context) {
    final RelatorioInadimplentes? r = relatorio;
    final String qtd = r == null
        ? ' '
        : r.quantidade == 0
            ? 'Nenhum inadimplente'
            : r.quantidade == 1
                ? '1 inadimplente'
                : '${r.quantidade} inadimplentes';
    return Material(
      elevation: 4,
      color: Theme.of(context).colorScheme.surface,
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 12),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: <Widget>[
              Row(
                children: <Widget>[
                  Expanded(
                    child: Text(
                      r == null ? ' ' : '$qtd até ${r.referencia}',
                      key: const Key('inadimplentes-resumo'),
                      style: Theme.of(context).textTheme.bodyMedium,
                    ),
                  ),
                  Text(
                    r == null ? '' : Dinheiro.formatar(r.totalDevidoCentavos),
                    key: const Key('inadimplentes-total'),
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              BotaoExportarExcel(baixar: baixar),
            ],
          ),
        ),
      ),
    );
  }
}
