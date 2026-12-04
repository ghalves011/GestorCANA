import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:share_plus/share_plus.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/widgets/app_scaffold.dart';
import '../../../core/widgets/confirm_dialog.dart';
import '../../../core/widgets/loading_view.dart';
import '../models/caixa.dart';
import '../providers/caixa_providers.dart';

/// Prestação de contas (RF31, RN22, RN23), igual ao DialogPrestacaoContasView do desktop:
/// - escolher o mês (só os já finalizados, em São Paulo);
/// - o texto vem montado da API e fica num campo EDITÁVEL;
/// - "Copiar" e "Compartilhar" usam o texto do campo, já com as alterações.
class AccountabilityScreen extends ConsumerStatefulWidget {
  const AccountabilityScreen({super.key, this.agora});

  /// Só para os testes fixarem "hoje"; null = relógio do aparelho.
  final DateTime? agora;

  static const String mensagemCopiado = 'Texto copiado, é só colar no WhatsApp';

  @override
  ConsumerState<AccountabilityScreen> createState() => _AccountabilityScreenState();
}

class _AccountabilityScreenState extends ConsumerState<AccountabilityScreen> {
  late final List<MesReferencia> _meses = mesesFinalizados(agora: widget.agora);
  late MesReferencia _mes = _meses.first; // o mês passado

  final TextEditingController _texto = TextEditingController();
  String _textoGerado = '';
  PrestacaoContas? _prestacao;
  String? _erro;
  bool _carregando = false;

  @override
  void initState() {
    super.initState();
    _carregar();
  }

  @override
  void dispose() {
    _texto.dispose();
    super.dispose();
  }

  bool get _foiEditado => _texto.text.trim().isNotEmpty && _texto.text != _textoGerado;

  Future<void> _carregar() async {
    setState(() {
      _carregando = true;
      _erro = null;
    });
    try {
      final PrestacaoContas p =
          await ref.read(caixaRepositoryProvider).prestacaoContas(ano: _mes.ano, mes: _mes.mes);
      if (!mounted) return;
      setState(() {
        _prestacao = p;
        _textoGerado = p.texto;
        _texto.text = p.texto;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _prestacao = null;
        _textoGerado = '';
        _texto.clear();
        _erro = e is ApiException ? e.message : e.toString();
      });
    } finally {
      if (mounted) setState(() => _carregando = false);
    }
  }

  /// Troca de mês: se o texto foi alterado, confirma antes de descartar.
  Future<void> _trocarMes(MesReferencia? novo) async {
    if (novo == null || novo == _mes) return;
    if (_foiEditado) {
      final bool descartar = await showConfirmDialog(
        context,
        title: 'Descartar alterações?',
        message: 'O texto foi alterado. Descartar as alterações e gerar o de ${novo.rotulo}?',
        confirmLabel: 'Descartar',
      );
      if (!descartar || !mounted) return;
    }
    setState(() => _mes = novo);
    await _carregar();
  }

  Future<void> _copiar() async {
    final String texto = _texto.text;
    if (texto.trim().isEmpty) return;
    await Clipboard.setData(ClipboardData(text: texto));
    if (!mounted) return;
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(const SnackBar(content: Text(AccountabilityScreen.mensagemCopiado)));
  }

  /// Folha de compartilhamento do sistema (share_plus): o tesoureiro escolhe o
  /// WhatsApp e o grupo. Vai o texto do campo, já editado.
  Future<void> _compartilhar() async {
    final String texto = _texto.text;
    if (texto.trim().isEmpty) return;
    await Share.share(texto, subject: 'Prestação de contas – ${_mes.rotulo}');
  }

  @override
  Widget build(BuildContext context) {
    final bool temTexto = !_carregando && _erro == null && _texto.text.trim().isNotEmpty;
    return AppScaffold(
      title: 'Prestação de contas',
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
        children: <Widget>[
          DropdownButtonFormField<MesReferencia>(
            key: const Key('prestacao-mes'),
            initialValue: _mes,
            decoration: const InputDecoration(
              labelText: 'Mês',
              helperText: 'Só meses já finalizados',
            ),
            items: <DropdownMenuItem<MesReferencia>>[
              for (final MesReferencia m in _meses)
                DropdownMenuItem<MesReferencia>(value: m, child: Text(m.rotulo)),
            ],
            onChanged: _carregando ? null : _trocarMes,
          ),
          const SizedBox(height: 16),
          if (_carregando)
            const SizedBox(height: 200, child: LoadingView())
          else if (_erro != null)
            _Erro(mensagem: _erro!, onRetry: _carregar)
          else ...<Widget>[
            if (_prestacao != null)
              Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Text(
                  'Adimplentes: ${_prestacao!.adimplentes} · Inadimplentes: ${_prestacao!.inadimplentes}'
                  ' · D.M: ${_prestacao!.dm}\n(sem goleiros e avulsos)',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ),
            TextField(
              key: const Key('prestacao-texto'),
              controller: _texto,
              keyboardType: TextInputType.multiline,
              minLines: 12,
              maxLines: null,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(
                labelText: 'Texto (pode editar antes de enviar)',
                alignLabelWithHint: true,
              ),
            ),
          ],
        ],
      ),
      bottomBar: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
          child: Row(
            children: <Widget>[
              Expanded(
                child: OutlinedButton.icon(
                  key: const Key('prestacao-copiar'),
                  icon: const Icon(Icons.copy),
                  label: const Text('Copiar'),
                  onPressed: temTexto ? _copiar : null,
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: ElevatedButton.icon(
                  key: const Key('prestacao-compartilhar'),
                  icon: const Icon(Icons.share),
                  label: const Text('Compartilhar'),
                  onPressed: temTexto ? _compartilhar : null,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Erro extends StatelessWidget {
  const _Erro({required this.mensagem, required this.onRetry});

  final String mensagem;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: <Widget>[
        Icon(Icons.error_outline, color: Theme.of(context).colorScheme.error, size: 40),
        const SizedBox(height: 8),
        Text(mensagem, textAlign: TextAlign.center),
        const SizedBox(height: 12),
        OutlinedButton(onPressed: onRetry, child: const Text('Tentar novamente')),
      ],
    );
  }
}
