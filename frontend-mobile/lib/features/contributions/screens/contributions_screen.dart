import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/utils/currency_format_utils.dart';
import '../../../core/widgets/app_scaffold.dart';
import '../../../core/widgets/confirm_dialog.dart';
import '../../../core/widgets/empty_state.dart';
import '../../../core/widgets/error_view.dart';
import '../../../core/widgets/loading_view.dart';
import '../../expenses/models/dinheiro.dart';
import '../../expenses/widgets/moeda_input_formatter.dart';
import '../../matches/models/temporada.dart';
import '../../matches/widgets/filtro_temporada.dart';
import '../models/contribuicao_linha.dart';
import '../models/contribuicao_regras.dart';
import '../providers/contribuicao_providers.dart';
import '../widgets/month_cell.dart';
import '../widgets/receipt_share_sheet.dart';
import 'delinquents_screen.dart';

/// Mirrors ContribuicaoView: Jan-Dec matrix per player for a season, with
/// bulk-generate, pay/reverse and receipt-share flows (toque), and D.M /
/// desconto (toque longo). Goleiros e avulsos não aparecem (a API já os tira).
/// O botão "Inadimplentes" abre o relatório de quem deve (InadimplentesScreen).
class ContributionsScreen extends ConsumerStatefulWidget {
  const ContributionsScreen({super.key});

  @override
  ConsumerState<ContributionsScreen> createState() => _ContributionsScreenState();
}

/// Ações do toque longo no mês.
enum _AcaoMes { marcarDm, removerDm, aplicarDesconto, alterarDesconto, removerDesconto }

class _ContributionsScreenState extends ConsumerState<ContributionsScreen> {
  final TextEditingController _searchController = TextEditingController();
  String _busca = '';
  bool _processando = false;

  // Coluna do jogador: apelido (padrão) ou nome. Não é guardada entre aberturas.
  ExibicaoJogador _exibicao = ExibicaoJogador.apelido;

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  String _nome(ContribuicaoLinha l) => ContribuicaoRegras.textoExibido(l, _exibicao);

  Future<void> _mostrarErro(Object e) async {
    if (mounted) {
      await showMessageDialog(context, title: 'Não foi possível concluir', message: e is ApiException ? e.message : e.toString());
    }
  }

  Future<void> _gerarLote(int ano) async {
    final bool confirmado = await showConfirmDialog(
      context,
      title: 'Gerar cobranças',
      message: 'Gerar as 12 cobranças mensais de $ano para todos os jogadores (pulando meses já existentes)?',
    );
    if (!confirmado) return;

    setState(() => _processando = true);
    try {
      final String resultado = await ref.read(contribuicaoRepositoryProvider).gerarLote(ano: ano);
      ref.invalidate(contribuicaoMatrizProvider);
      if (mounted) await showMessageDialog(context, title: 'Gerar Lote', message: resultado);
    } catch (e) {
      if (mounted) {
        await showMessageDialog(context, title: 'Erro', message: e is ApiException ? e.message : e.toString());
      }
    } finally {
      if (mounted) setState(() => _processando = false);
    }
  }

  // --- TOQUE: pagar, recibo, estorno ---

  Future<void> _tocarMes(ContribuicaoLinha linha, int mesUm, int ano) async {
    final MesContribuicao? m = linha.mes(mesUm);
    final String referencia = CurrencyFormatUtils.formatarReferencia(mesUm, ano);

    if (m != null && m.emDm) {
      await showMessageDialog(
        context,
        title: 'Mês em D.M',
        message: 'O mês $referencia está em D.M para ${_nome(linha)} (sem cobrança).\n'
            'Para cobrar este mês, toque e segure o mês e escolha "Remover D.M".',
      );
      return;
    }

    if (m == null || !m.pago) {
      // Com a cobrança gerada, a API grava o valor devido (mensalidade - desconto)
      final String valor = m == null
          ? Dinheiro.formatar(5000)
          : '${Dinheiro.formatar(m.valorDevidoCentavos)}'
              '${m.temDesconto ? ' (desconto de ${Dinheiro.formatar(m.descontoCentavos)})' : ''}';
      final bool confirmar = await showConfirmDialog(
        context,
        title: 'Registrar pagamento',
        message: 'Registrar pagamento de ${_nome(linha)} para $referencia?\nValor: $valor',
      );
      if (!confirmar) return;

      try {
        await ref.read(contribuicaoRepositoryProvider).registrarPagamento(
              jogadorId: linha.jogadorId,
              mes: mesUm,
              ano: ano,
            );
        ref.invalidate(contribuicaoMatrizProvider);
        final String recibo = await ref
            .read(contribuicaoRepositoryProvider)
            .obterRecibo(jogadorId: linha.jogadorId, mes: mesUm, ano: ano);
        if (mounted) await showReceiptShareSheet(context, recibo: recibo);
      } catch (e) {
        if (mounted) {
          await showMessageDialog(context, title: 'Erro', message: e is ApiException ? e.message : e.toString());
        }
      }
      return;
    }

    if (!mounted) return;
    final String? acao = await showModalBottomSheet<String>(
      context: context,
      builder: (BuildContext context) {
        return SafeArea(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: <Widget>[
              ListTile(
                leading: const Icon(Icons.receipt_long),
                title: const Text('Gerar / compartilhar recibo'),
                onTap: () => Navigator.of(context).pop('recibo'),
              ),
              ListTile(
                leading: const Icon(Icons.undo),
                title: const Text('Estornar pagamento'),
                onTap: () => Navigator.of(context).pop('estornar'),
              ),
            ],
          ),
        );
      },
    );
    if (!mounted) return;

    if (acao == 'recibo') {
      try {
        final String recibo = await ref
            .read(contribuicaoRepositoryProvider)
            .obterRecibo(jogadorId: linha.jogadorId, mes: mesUm, ano: ano);
        if (mounted) await showReceiptShareSheet(context, recibo: recibo);
      } catch (e) {
        if (mounted) {
          await showMessageDialog(context, title: 'Erro', message: e is ApiException ? e.message : e.toString());
        }
      }
    } else if (acao == 'estornar') {
      final String aviso =
          m.temDesconto ? '\nO desconto de ${Dinheiro.formatar(m.descontoCentavos)} será mantido.' : '';
      final bool confirmar = await showConfirmDialog(
        context,
        title: 'Estornar pagamento',
        message: 'Estornar o pagamento de ${_nome(linha)} em $referencia?$aviso',
        destructive: true,
      );
      if (!confirmar) return;
      try {
        // O estorno volta o mês para PENDENTE (a cobrança não é apagada)
        await ref.read(contribuicaoRepositoryProvider).estornarPagamento(jogadorId: linha.jogadorId, mes: mesUm, ano: ano);
        ref.invalidate(contribuicaoMatrizProvider);
      } catch (e) {
        if (mounted) {
          await showMessageDialog(context, title: 'Erro', message: e is ApiException ? e.message : e.toString());
        }
      }
    }
  }

  // --- TOQUE LONGO: D.M e desconto (RF28, RN20, RN21) ---

  Future<void> _menuMes(ContribuicaoLinha linha, int mesUm, int ano) async {
    final MesContribuicao? m = linha.mes(mesUm);
    final String? motivo = ContribuicaoRegras.motivoSemOpcoes(m);

    Widget opcao(_AcaoMes acao, IconData icone, String texto, bool habilitada) {
      return ListTile(
        leading: Icon(icone),
        title: Text(texto),
        enabled: habilitada,
        onTap: habilitada ? () => Navigator.of(context).pop(acao) : null,
      );
    }

    final _AcaoMes? acao = await showModalBottomSheet<_AcaoMes>(
      context: context,
      isScrollControlled: true,
      builder: (BuildContext context) {
        return SafeArea(
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: <Widget>[
                ListTile(
                  title: Text(
                    '${_nome(linha)} • ${CurrencyFormatUtils.formatarReferencia(mesUm, ano)}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(fontWeight: FontWeight.bold),
                  ),
                  subtitle: Text(ContribuicaoRegras.descricao(m)),
                ),
                if (motivo != null)
                  Padding(
                    padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
                    child: Text(motivo, style: const TextStyle(fontStyle: FontStyle.italic)),
                  ),
                const Divider(height: 1),
                opcao(_AcaoMes.marcarDm, Icons.block, 'Marcar como D.M', ContribuicaoRegras.podeMarcarDm(m)),
                opcao(_AcaoMes.removerDm, Icons.undo, 'Remover D.M', ContribuicaoRegras.podeRemoverDm(m)),
                const Divider(height: 1),
                opcao(_AcaoMes.aplicarDesconto, Icons.local_offer_outlined, 'Aplicar desconto',
                    ContribuicaoRegras.podeAplicarDesconto(m)),
                opcao(_AcaoMes.alterarDesconto, Icons.edit_outlined, 'Alterar desconto',
                    ContribuicaoRegras.podeAlterarDesconto(m)),
                opcao(_AcaoMes.removerDesconto, Icons.delete_outline, 'Remover desconto',
                    ContribuicaoRegras.podeRemoverDesconto(m)),
              ],
            ),
          ),
        );
      },
    );
    if (acao == null || !mounted || m == null) return;

    final String descMes = '${CurrencyFormatUtils.formatarReferencia(mesUm, ano)} de ${_nome(linha)}';
    final repo = ref.read(contribuicaoRepositoryProvider);

    switch (acao) {
      case _AcaoMes.marcarDm:
        final String aviso = m.temDesconto
            ? '\nO desconto de ${Dinheiro.formatar(m.descontoCentavos)} fica guardado e volta a valer ao remover o D.M.'
            : '';
        if (!await showConfirmDialog(context,
            title: 'Marcar como D.M',
            message: 'Marcar $descMes como D.M?\nO mês fica sem cobrança (R\$ 0,00) e não conta como dívida.$aviso')) {
          return;
        }
        await _executar(() => repo.marcarDm(jogadorId: linha.jogadorId, mes: mesUm, ano: ano), 'Mês marcado como D.M.');
      case _AcaoMes.removerDm:
        if (!await showConfirmDialog(context,
            title: 'Remover D.M', message: 'Remover o D.M de $descMes?\nO mês volta a ficar pendente.')) {
          return;
        }
        await _executar(() => repo.removerDm(jogadorId: linha.jogadorId, mes: mesUm, ano: ano),
            'D.M removido. O mês voltou a ficar pendente.');
      case _AcaoMes.aplicarDesconto:
      case _AcaoMes.alterarDesconto:
        final int? desconto = await _pedirDesconto(m, descMes, alterar: acao == _AcaoMes.alterarDesconto);
        if (desconto == null || !mounted) return;
        if (desconto == m.mensalidadeCentavos &&
            !await showConfirmDialog(context,
                title: 'Desconto de 100%',
                message: 'Desconto de ${Dinheiro.formatar(desconto)} (100%).\n'
                    'O mês fica quitado automaticamente (R\$ 0,00) e aparece como "Desc. 100%".')) {
          return;
        }
        await _executar(
          () => repo.aplicarDesconto(jogadorId: linha.jogadorId, mes: mesUm, ano: ano, descontoCentavos: desconto),
          'Desconto de ${Dinheiro.formatar(desconto)} aplicado. '
          'A pagar: ${Dinheiro.formatar(m.mensalidadeCentavos - desconto)}.',
        );
      case _AcaoMes.removerDesconto:
        if (!await showConfirmDialog(context,
            title: 'Remover desconto',
            message: 'Remover o desconto de ${Dinheiro.formatar(m.descontoCentavos)} de $descMes?')) {
          return;
        }
        await _executar(
            () => repo.removerDesconto(jogadorId: linha.jogadorId, mes: mesUm, ano: ano), 'Desconto removido.');
    }
  }

  /// Pede o desconto e valida 0 <= desconto <= mensalidade antes de enviar. null = cancelado.
  Future<int?> _pedirDesconto(MesContribuicao m, String descMes, {required bool alterar}) {
    return showDialog<int>(
      context: context,
      builder: (BuildContext context) => _DialogoDesconto(mes: m, descricaoMes: descMes, alterar: alterar),
    );
  }

  /// Chama a API, recarrega a matriz e avisa o resultado (ou a recusa da API: 400, 401, 404, 409).
  Future<void> _executar(Future<void> Function() chamada, String sucesso) async {
    setState(() => _processando = true);
    try {
      await chamada();
      ref.invalidate(contribuicaoMatrizProvider);
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(sucesso)));
      }
    } catch (e) {
      ref.invalidate(contribuicaoMatrizProvider);
      await _mostrarErro(e);
    } finally {
      if (mounted) setState(() => _processando = false);
    }
  }

  /// "Exibir: Apelido | Nome" à esquerda e o botão "Inadimplentes" à direita.
  Widget _seletorExibicao() {
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 0, 12, 8),
      child: Row(
        children: <Widget>[
          Expanded(child: _wrapExibicao()),
          const SizedBox(width: 8),
          // Relatório de quem deve, quais meses e quanto (só meses já vencidos)
          OutlinedButton.icon(
            key: const Key('botao-inadimplentes'),
            icon: const Icon(Icons.money_off_outlined, size: 18),
            label: const Text('Inadimplentes'),
            onPressed: () => Navigator.of(context).push(
              MaterialPageRoute<void>(builder: (_) => const InadimplentesScreen()),
            ),
          ),
        ],
      ),
    );
  }

  Widget _wrapExibicao() {
    // Wrap: em tela estreita (ou fonte grande) o seletor desce para a linha de baixo
    // em vez de estourar a largura.
    return Wrap(
      spacing: 8,
      runSpacing: 4,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: <Widget>[
        const Text('Exibir:'),
        SegmentedButton<ExibicaoJogador>(
          showSelectedIcon: false,
          style: const ButtonStyle(visualDensity: VisualDensity.compact),
          segments: const <ButtonSegment<ExibicaoJogador>>[
            ButtonSegment<ExibicaoJogador>(value: ExibicaoJogador.apelido, label: Text('Apelido')),
            ButtonSegment<ExibicaoJogador>(value: ExibicaoJogador.nome, label: Text('Nome')),
          ],
          selected: <ExibicaoJogador>{_exibicao},
          onSelectionChanged: (Set<ExibicaoJogador> s) => setState(() => _exibicao = s.first),
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    return AppScaffold(
      title: 'Contribuições',
      // Ano encerrado continua aceitando pagamento, estorno, desconto e D.M
      body: FiltroTemporada(
        financeiro: true,
        builder: (BuildContext context, Temporada temporada) => _conteudo(temporada.ano),
      ),
    );
  }

  Widget _conteudo(int ano) {
    final ContribuicaoFiltro filtro = ContribuicaoFiltro(ano: ano, busca: _busca);
    final AsyncValue<List<ContribuicaoLinha>> async = ref.watch(contribuicaoMatrizProvider(filtro));

    return Column(
      children: <Widget>[
        Padding(
          padding: const EdgeInsets.all(12),
          child: Row(
            children: <Widget>[
              Expanded(
                child: TextField(
                  controller: _searchController,
                  decoration: const InputDecoration(
                    prefixIcon: Icon(Icons.search),
                    hintText: 'Buscar jogador (apelido ou nome)',
                  ),
                  onChanged: (String v) => setState(() => _busca = v),
                ),
              ),
              const SizedBox(width: 8),
              IconButton.filled(
                tooltip: 'Gerar cobranças do ano',
                onPressed: _processando ? null : () => _gerarLote(ano),
                icon: const Icon(Icons.playlist_add),
              ),
            ],
          ),
        ),
        _seletorExibicao(),
        Expanded(
          child: async.when(
            loading: () => const LoadingView(),
            error: (Object error, StackTrace stackTrace) =>
                ErrorView(error: error, onRetry: () => ref.invalidate(contribuicaoMatrizProvider(filtro))),
            data: (List<ContribuicaoLinha> linhas) {
              if (linhas.isEmpty) {
                return const EmptyState(message: 'Nenhum jogador encontrado.');
              }
              final List<ContribuicaoLinha> ordenadas = ContribuicaoRegras.ordenar(linhas, _exibicao);
              final bool exibindoNome = _exibicao == ExibicaoJogador.nome;
              return ListView.separated(
                itemCount: ordenadas.length,
                separatorBuilder: (_, __) => const Divider(height: 1),
                itemBuilder: (BuildContext context, int index) {
                  final ContribuicaoLinha linha = ordenadas[index];
                  final String exibido = _nome(linha);
                  return Padding(
                    padding: const EdgeInsets.symmetric(vertical: 8, horizontal: 12),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: <Widget>[
                        // Uma linha só: nome longo é cortado com "…" e nunca empurra os meses.
                        // Segurar o nome mostra o texto completo e o outro valor.
                        Tooltip(
                          message: '${exibindoNome ? 'Nome' : 'Apelido'}: $exibido\n'
                              '${exibindoNome ? 'Apelido' : 'Nome'}: '
                              '${ContribuicaoRegras.textoAlternativo(linha, _exibicao)}',
                          child: Text(
                            exibido,
                            key: ValueKey<String>('nome-${linha.jogadorId}'),
                            maxLines: 1,
                            softWrap: false,
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(fontWeight: FontWeight.bold),
                          ),
                        ),
                        const SizedBox(height: 8),
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: List<Widget>.generate(12, (int i) {
                            return MonthCell(
                              mesIndex0: i,
                              mes: linha.meses[i],
                              onTap: () => _tocarMes(linha, i + 1, ano),
                              onLongPress: () => _menuMes(linha, i + 1, ano),
                            );
                          }),
                        ),
                      ],
                    ),
                  );
                },
              );
            },
          ),
        ),
      ],
    );
  }
}

/// Diálogo do valor do desconto. É dono do próprio controller e só o descarta no dispose,
/// depois da animação de saída (descartar antes quebra o campo enquanto o diálogo fecha).
class _DialogoDesconto extends StatefulWidget {
  const _DialogoDesconto({required this.mes, required this.descricaoMes, required this.alterar});

  final MesContribuicao mes;
  final String descricaoMes;
  final bool alterar;

  @override
  State<_DialogoDesconto> createState() => _DialogoDescontoState();
}

class _DialogoDescontoState extends State<_DialogoDesconto> {
  late final TextEditingController _campo = TextEditingController(
    text: widget.alterar ? Dinheiro.formatarSemSimbolo(widget.mes.descontoCentavos) : '',
  );
  String? _erro;

  @override
  void dispose() {
    _campo.dispose();
    super.dispose();
  }

  void _confirmar() {
    final int? centavos = Dinheiro.lerDigitado(_campo.text);
    final String? problema = ContribuicaoRegras.validarDesconto(centavos, widget.mes.mensalidadeCentavos);
    if (problema != null) {
      setState(() => _erro = problema);
      return;
    }
    Navigator.of(context).pop(centavos);
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(widget.alterar ? 'Alterar desconto' : 'Aplicar desconto'),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Text(widget.descricaoMes),
            const SizedBox(height: 4),
            Text('Mensalidade: ${Dinheiro.formatar(widget.mes.mensalidadeCentavos)}'),
            const SizedBox(height: 12),
            TextField(
              key: const Key('campoDesconto'),
              controller: _campo,
              autofocus: true,
              keyboardType: TextInputType.number,
              inputFormatters: <TextInputFormatter>[MoedaInputFormatter()],
              decoration: InputDecoration(
                labelText: 'Valor do desconto',
                prefixText: 'R\$ ',
                hintText: '0,00',
                errorText: _erro,
                errorMaxLines: 3,
              ),
              onChanged: (_) {
                if (_erro != null) setState(() => _erro = null);
              },
              onSubmitted: (_) => _confirmar(),
            ),
          ],
        ),
      ),
      actions: <Widget>[
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Cancelar')),
        FilledButton(onPressed: _confirmar, child: const Text('Confirmar')),
      ],
    );
  }
}
