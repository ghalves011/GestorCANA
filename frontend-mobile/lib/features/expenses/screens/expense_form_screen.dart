import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/utils/date_format_utils.dart';
import '../../../core/widgets/confirm_dialog.dart';
import '../../../core/widgets/loading_view.dart';
import '../data/despesa_repository.dart';
import '../models/despesa.dart';
import '../models/dinheiro.dart';
import '../models/tipo_despesa.dart';
import '../../reports/providers/relatorio_providers.dart';
import '../providers/despesa_providers.dart';
import '../widgets/moeda_input_formatter.dart';
import 'expense_search_screen.dart';

/// Cadastro de despesas (RF13-RF16), no padrão do PlayerFormScreen.
///
/// - Abre numa despesa NOVA, em branco (só a data começa com hoje).
/// - Ao salvar, confirma com o que a API gravou e volta limpo para "nova
///   despesa": nada do lançamento anterior é lembrado ou sugerido.
/// - A pesquisa fica numa tela própria; a despesa escolhida lá abre aqui
///   para editar, e só então aparece o botão Excluir.
class ExpenseFormScreen extends ConsumerStatefulWidget {
  const ExpenseFormScreen({super.key});

  @override
  ConsumerState<ExpenseFormScreen> createState() => _ExpenseFormScreenState();
}

class _ExpenseFormScreenState extends ConsumerState<ExpenseFormScreen> {
  final TextEditingController _nome = TextEditingController();
  final TextEditingController _quantidade = TextEditingController();
  final TextEditingController _valor = TextEditingController();
  final TextEditingController _descricao = TextEditingController();

  DateTime _data = hojeEmSaoPaulo();
  String? _tipo;
  int? _idEmEdicao;

  // Muda a cada limpeza/carga: recria o dropdown de tipo (initialValue só vale na criação).
  int _geracao = 0;

  // Mensagens da API por campo (nome, descricao, data, tipo, quantidade, valorUnitario).
  Map<String, String> _erros = <String, String>{};

  bool _salvando = false;
  bool _carregando = false;

  bool get _editando => _idEmEdicao != null;
  int? get _qtd => int.tryParse(_quantidade.text.trim());
  int? get _valorCentavos => Dinheiro.lerDigitado(_valor.text);

  /// RF16: total = quantidade × valor unitário, recalculado a cada tecla (só para mostrar).
  int? get _totalCentavos => (_qtd != null && _valorCentavos != null) ? _qtd! * _valorCentavos! : null;

  @override
  void dispose() {
    _nome.dispose();
    _quantidade.dispose();
    _valor.dispose();
    _descricao.dispose();
    super.dispose();
  }

  // --- Ações ---

  /// Formulário limpo, pronto para lançar.
  void _novaDespesa() {
    FocusScope.of(context).unfocus();
    setState(() {
      _nome.clear();
      _quantidade.clear();
      _valor.clear();
      _descricao.clear();
      _data = hojeEmSaoPaulo();
      _tipo = null;
      _idEmEdicao = null;
      _erros = <String, String>{};
      _geracao++;
    });
  }

  void _preencher(Despesa d) {
    setState(() {
      _idEmEdicao = d.id;
      _nome.text = d.nome;
      _quantidade.text = '${d.quantidade}';
      _valor.text = Dinheiro.formatarSemSimbolo(d.valorUnitarioCentavos);
      _descricao.text = d.descricao ?? '';
      _data = d.data;
      _tipo = d.tipo;
      _erros = <String, String>{};
      _geracao++;
    });
  }

  void _limparErro(String campo) {
    if (_erros.containsKey(campo)) {
      setState(() => _erros = Map<String, String>.of(_erros)..remove(campo));
    }
  }

  Future<void> _escolherData() async {
    final DateTime hoje = hojeEmSaoPaulo();
    final DateTime inicial = _data.isAfter(hoje) ? hoje : _data;
    final DateTime primeira = inicial.isBefore(DateTime(2000)) ? inicial : DateTime(2000);
    final DateTime? escolhida = await showDatePicker(
      context: context,
      initialDate: inicial,
      firstDate: primeira,
      lastDate: hoje, // RN07: sem datas futuras (hoje em São Paulo)
      // Botões, meses e formato dd/mm/aaaa vêm da localização pt-BR do app;
      // aqui só os textos com sentido próprio desta tela.
      helpText: 'Data da despesa',
      errorInvalidText: 'A data não pode ser futura',
    );
    if (escolhida != null) {
      setState(() => _data = escolhida);
      _limparErro('data');
    }
  }

  Future<void> _pesquisar() async {
    final int? id = await Navigator.of(context).push<int>(
      MaterialPageRoute<int>(builder: (_) => const ExpenseSearchScreen()),
    );
    if (id == null || !mounted) return;

    setState(() => _carregando = true);
    try {
      // Busca de novo para editar o que está gravado agora
      final Despesa? despesa = await ref.read(despesaRepositoryProvider).obterPorId(id);
      if (!mounted) return;
      if (despesa == null) {
        await showMessageDialog(context,
            title: 'Despesas', message: 'Esta despesa não existe mais (pode ter sido excluída).');
        return;
      }
      _preencher(despesa);
    } catch (e) {
      if (mounted) await showMessageDialog(context, title: 'Erro', message: _mensagem(e));
    } finally {
      if (mounted) setState(() => _carregando = false);
    }
  }

  Future<void> _gravar() async {
    FocusScope.of(context).unfocus();
    final bool edicao = _editando;
    // Campos vazios vão como null: a API devolve a mensagem de cada um (RNF16).
    final Map<String, dynamic> corpo = despesaRequestJson(
      nome: _nome.text,
      descricao: _descricao.text,
      data: _data,
      tipo: _tipo,
      quantidade: _qtd,
      valorUnitarioCentavos: _valorCentavos,
    );

    setState(() => _salvando = true);
    try {
      final Despesa salva = await ref.read(despesaRepositoryProvider).salvar(id: _idEmEdicao, corpo: corpo);
      ref.invalidate(despesasDoPeriodoProvider);
      ref.invalidate(relatorioDespesasProvider);
      if (!mounted) return;

      // Confirma com o que a API gravou de verdade e volta para "nova despesa"
      _novaDespesa();
      _mostrarSnack('${edicao ? 'Despesa alterada' : 'Despesa salva'}: ${salva.resumo}');
    } on DespesaValidacaoException catch (e) {
      if (!mounted) return;
      setState(() => _erros = e.erros);
      // Erros sem campo na tela (ex.: "corpo") vão para um diálogo
      final List<String> semCampo = e.erros.entries
          .where((MapEntry<String, String> m) => !_camposDaTela.contains(m.key))
          .map((MapEntry<String, String> m) => m.value)
          .toList();
      if (semCampo.isNotEmpty) {
        await showMessageDialog(context, title: 'Não foi possível salvar', message: semCampo.join('\n'));
      } else {
        _mostrarSnack('Corrija os campos destacados.');
      }
    } catch (e) {
      if (mounted) await showMessageDialog(context, title: 'Não foi possível salvar', message: _mensagem(e));
    } finally {
      if (mounted) setState(() => _salvando = false);
    }
  }

  Future<void> _excluir() async {
    final int? id = _idEmEdicao;
    if (id == null) return;
    final String nome = _nome.text.trim();
    final bool confirmado = await showConfirmDialog(
      context,
      title: 'Excluir despesa',
      message: 'Deseja realmente excluir a despesa "$nome"? Esta ação não pode ser desfeita.',
      confirmLabel: 'Excluir',
      destructive: true,
    );
    if (!confirmado || !mounted) return; // cancelar mantém a despesa como está

    try {
      await ref.read(despesaRepositoryProvider).excluir(id);
      ref.invalidate(despesasDoPeriodoProvider);
      ref.invalidate(relatorioDespesasProvider);
      if (!mounted) return;
      _novaDespesa();
      _mostrarSnack('Despesa excluída: $nome');
    } catch (e) {
      if (mounted) await showMessageDialog(context, title: 'A despesa NÃO foi excluída', message: _mensagem(e));
    }
  }

  static const Set<String> _camposDaTela = <String>{
    'nome', 'descricao', 'data', 'tipo', 'quantidade', 'valorUnitario', //
  };

  String _mensagem(Object e) => e is ApiException ? e.message : e.toString();

  void _mostrarSnack(String texto) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(texto), duration: const Duration(seconds: 5)));
  }

  // --- Tela ---

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text(_editando ? 'Editar despesa' : 'Nova despesa'),
        actions: <Widget>[
          IconButton(icon: const Icon(Icons.search), tooltip: 'Pesquisa', onPressed: _salvando ? null : _pesquisar),
          if (_editando)
            IconButton(
              icon: const Icon(Icons.delete_outline),
              tooltip: 'Excluir',
              onPressed: _salvando ? null : _excluir,
            ),
        ],
      ),
      body: _carregando ? const LoadingView() : _formulario(context),
      bottomNavigationBar: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Row(
            children: <Widget>[
              Expanded(
                child: OutlinedButton(
                  onPressed: _salvando ? null : _novaDespesa,
                  child: Text(_editando ? 'Cancelar edição' : 'Limpar'),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                flex: 2,
                child: ElevatedButton(
                  onPressed: _salvando || _carregando ? null : _gravar,
                  child: _salvando
                      ? const SizedBox(
                          width: 20,
                          height: 20,
                          child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                        )
                      : const Text('GRAVAR'),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _formulario(BuildContext context) {
    final AsyncValue<List<TipoDespesa>> tiposAsync = ref.watch(tiposDespesaProvider);
    final List<TipoDespesa> tipos = tiposAsync.valueOrNull ?? const <TipoDespesa>[];
    final bool outros = _tipo == TipoDespesa.outros;
    final int? total = _totalCentavos;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: <Widget>[
        // Sem sugestões do teclado nem preenchimento automático (nada é lembrado)
        TextField(
          key: const Key('campo-nome'),
          controller: _nome,
          enableSuggestions: false,
          autocorrect: false,
          autofillHints: null, // null desliga o autofill do sistema (o padrão <String>[] não desliga)
          textCapitalization: TextCapitalization.sentences,
          maxLength: 100,
          decoration: InputDecoration(labelText: 'Nome (item) *', errorText: _erros['nome'], counterText: ''),
          onChanged: (_) => _limparErro('nome'),
        ),
        const SizedBox(height: 12),
        InkWell(
          key: const Key('campo-data'),
          onTap: _escolherData,
          child: InputDecorator(
            decoration: InputDecoration(
              labelText: 'Data *',
              errorText: _erros['data'],
              suffixIcon: const Icon(Icons.calendar_today),
            ),
            child: Text(DateFormatUtils.paraUsuario(_data)),
          ),
        ),
        const SizedBox(height: 12),
        DropdownButtonFormField<String>(
          key: ValueKey<String>('tipo-$_geracao-${tipos.length}'),
          initialValue: tipos.any((TipoDespesa t) => t.valor == _tipo) ? _tipo : null,
          isExpanded: true,
          hint: const Text('Selecione o tipo'),
          decoration: InputDecoration(
            labelText: 'Tipo *',
            errorText: _erros['tipo'] ?? (tiposAsync.hasError ? 'Não foi possível carregar os tipos.' : null),
            suffixIcon: tiposAsync.hasError
                ? IconButton(
                    icon: const Icon(Icons.refresh),
                    tooltip: 'Tentar de novo',
                    onPressed: () => ref.invalidate(tiposDespesaProvider),
                  )
                : null,
          ),
          items: tipos
              .map((TipoDespesa t) => DropdownMenuItem<String>(value: t.valor, child: Text(t.rotulo)))
              .toList(),
          onChanged: (String? v) {
            setState(() => _tipo = v);
            _limparErro('tipo');
            if (v != TipoDespesa.outros) _limparErro('descricao');
          },
        ),
        const SizedBox(height: 12),
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Expanded(
              child: TextField(
                key: const Key('campo-quantidade'),
                controller: _quantidade,
                keyboardType: TextInputType.number,
                enableSuggestions: false,
                autocorrect: false,
                autofillHints: null, // null desliga o autofill do sistema (o padrão <String>[] não desliga)
                // 8 dígitos: o total (em centavos) continua cabendo num int
                inputFormatters: <TextInputFormatter>[
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(8),
                ],
                decoration: InputDecoration(labelText: 'Quantidade *', errorText: _erros['quantidade']),
                onChanged: (_) {
                  setState(() {});
                  _limparErro('quantidade');
                },
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: TextField(
                key: const Key('campo-valor'),
                controller: _valor,
                keyboardType: TextInputType.number,
                enableSuggestions: false,
                autocorrect: false,
                autofillHints: null, // null desliga o autofill do sistema (o padrão <String>[] não desliga)
                inputFormatters: <TextInputFormatter>[MoedaInputFormatter()],
                decoration: InputDecoration(
                  labelText: 'Valor unitário *',
                  prefixText: 'R\$ ',
                  hintText: '0,00',
                  errorText: _erros['valorUnitario'],
                ),
                onChanged: (_) {
                  setState(() {});
                  _limparErro('valorUnitario');
                },
              ),
            ),
          ],
        ),
        const SizedBox(height: 12),
        Card(
          margin: EdgeInsets.zero,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
            child: Row(
              children: <Widget>[
                const Expanded(child: Text('Total (quantidade × valor unitário)')),
                Text(
                  total == null ? 'R\$ —' : Dinheiro.formatar(total),
                  key: const Key('total-calculado'),
                  style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.bold),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        TextField(
          key: const Key('campo-descricao'),
          controller: _descricao,
          enableSuggestions: false,
          autocorrect: false,
          autofillHints: null, // null desliga o autofill do sistema (o padrão <String>[] não desliga)
          textCapitalization: TextCapitalization.sentences,
          maxLength: 500,
          minLines: 2,
          maxLines: 5,
          decoration: InputDecoration(
            // RN05: com o tipo Outros a descrição passa a ser obrigatória
            labelText: outros ? 'Descrição (obrigatória para Outros) *' : 'Descrição (opcional)',
            errorText: _erros['descricao'],
            alignLabelWithHint: true,
          ),
          onChanged: (_) => _limparErro('descricao'),
        ),
      ],
    );
  }
}
