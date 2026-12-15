import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../models/jogador.dart';
import 'padrinho_dropdown.dart';
import 'player_form_controllers.dart';

const List<String> kPosicoes = <String>['GOLEIRO', 'LATERAL', 'ZAGUEIRO', 'VOLANTE', 'MEIA', 'ATACANTE'];

/// Normalizes a value loaded from the backend (trim + uppercase, then
/// [sinonimos] lookup) so it safely matches one of [validos]. Returns null
/// — rather than an unmatched value — when nothing matches, since a
/// DropdownButtonFormField crashes if its value isn't exactly one of its
/// items; null just shows the field unset instead of throwing.
String? normalizarValorDropdown(String? bruto, List<String> validos, [Map<String, String> sinonimos = const <String, String>{}]) {
  if (bruto == null) return null;
  final String upper = bruto.trim().toUpperCase();
  if (upper.isEmpty) return null;
  if (validos.contains(upper)) return upper;
  final String? mapeado = sinonimos[upper];
  if (mapeado != null && validos.contains(mapeado)) return mapeado;
  return null;
}

/// Short form (GOL/LAT/ZAG/VOL/MEI/ATA) of each entry in [kPosicoes], for
/// compact display (e.g. attendance lists).
const Map<String, String> kPosicaoAbreviada = <String, String>{
  'GOLEIRO': 'Gol',
  'LATERAL': 'Lat',
  'ZAGUEIRO': 'Zag',
  'VOLANTE': 'Vol',
  'MEIA': 'Mei',
  'ATACANTE': 'Ata',
};

/// [posicao] abbreviated via [kPosicaoAbreviada], or '' if unset/unrecognized.
String posicaoAbreviada(String? posicao) => kPosicaoAbreviada[(posicao ?? '').trim().toUpperCase()] ?? '';

/// Aba "Dados do grupo" (RF07): posição, nível, número da camisa, data de
/// admissão e padrinho.
class PlayerSportsTab extends StatelessWidget {
  const PlayerSportsTab({
    super.key,
    required this.controllers,
    required this.enabled,
    required this.posicao,
    required this.onPosicaoChanged,
    required this.jogadores,
    required this.currentPlayerId,
    required this.padrinhoId,
    required this.onPadrinhoChanged,
  });

  final PlayerFormControllers controllers;
  final bool enabled;
  final String? posicao;
  final ValueChanged<String?> onPosicaoChanged;
  final List<Jogador> jogadores;
  final int? currentPlayerId;
  final int? padrinhoId;
  final ValueChanged<int?> onPadrinhoChanged;

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: <Widget>[
        DropdownButtonFormField<String?>(
          initialValue: posicao,
          decoration: const InputDecoration(labelText: 'Posição'),
          items: kPosicoes
              .map((String p) => DropdownMenuItem<String?>(value: p, child: Text(p)))
              .toList(),
          onChanged: enabled ? onPosicaoChanged : null,
        ),
        const SizedBox(height: 12),
        Row(
          children: <Widget>[
            Expanded(
              child: TextFormField(
                controller: controllers.nivel,
                enabled: enabled,
                keyboardType: TextInputType.number,
                inputFormatters: <TextInputFormatter>[FilteringTextInputFormatter.digitsOnly],
                decoration: const InputDecoration(labelText: 'Nível (1-100)'),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: TextFormField(
                controller: controllers.numCamisa,
                enabled: enabled,
                keyboardType: TextInputType.number,
                inputFormatters: <TextInputFormatter>[FilteringTextInputFormatter.digitsOnly],
                decoration: const InputDecoration(labelText: 'Nº da camisa'),
              ),
            ),
          ],
        ),
        const SizedBox(height: 12),
        TextFormField(
          controller: controllers.dataAdmissao,
          enabled: enabled,
          keyboardType: TextInputType.datetime,
          decoration: const InputDecoration(labelText: 'Admissão (dd/mm/aaaa) *'),
        ),
        const SizedBox(height: 12),
        PadrinhoDropdown(
          jogadores: jogadores,
          currentPlayerId: currentPlayerId,
          selectedPadrinhoId: padrinhoId,
          onChanged: onPadrinhoChanged,
          enabled: enabled,
        ),
      ],
    );
  }
}
