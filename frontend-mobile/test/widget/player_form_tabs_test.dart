import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/core/theme/app_theme.dart';
import 'package:gestorcana_mobile/features/players/models/jogador.dart';
import 'package:gestorcana_mobile/features/players/widgets/player_form_controllers.dart';
import 'package:gestorcana_mobile/features/players/widgets/player_personal_tab.dart';
import 'package:gestorcana_mobile/features/players/widgets/player_sports_tab.dart';

/// RF06/RF07: abas do cadastro sem os 6 campos removidos, com o contato de
/// emergência ao lado do telefone de emergência e sem nada cortado em tela estreita.
void main() {
  late PlayerFormControllers controllers;

  setUp(() => controllers = PlayerFormControllers());
  tearDown(() => controllers.dispose());

  Future<void> montar(WidgetTester tester, Widget aba, double largura) async {
    tester.view.devicePixelRatio = 1;
    // Alto o bastante para o ListView construir todos os campos
    tester.view.physicalSize = Size(largura, 2000);
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: aba)));
  }

  Widget abaGrupo() => PlayerSportsTab(
        controllers: controllers,
        enabled: true,
        posicao: null,
        onPosicaoChanged: (_) {},
        jogadores: const <Jogador>[],
        currentPlayerId: null,
        padrinhoId: null,
        onPadrinhoChanged: (_) {},
      );

  final Finder telefone = find.byKey(const Key('campoTelefoneEmergencia'));
  final Finder contato = find.byKey(const Key('campoContatoEmergencia'));

  testWidgets('tela larga: telefone e contato de emergência lado a lado', (WidgetTester tester) async {
    await montar(tester, PlayerPersonalTab(controllers: controllers, enabled: true), 1200);

    expect(find.text('Contato de emergência'), findsOneWidget);
    expect(tester.getTopLeft(telefone).dy, tester.getTopLeft(contato).dy);
    expect(tester.getTopLeft(contato).dx, greaterThan(tester.getTopLeft(telefone).dx));
  });

  testWidgets('tela estreita (320): os dois campos empilham em vez de cortar os rótulos', (WidgetTester tester) async {
    await montar(tester, PlayerPersonalTab(controllers: controllers, enabled: true), 320);

    expect(tester.takeException(), isNull);
    expect(tester.getTopLeft(contato).dy, greaterThan(tester.getTopLeft(telefone).dy));
    expect(tester.getSize(contato).width, tester.getSize(telefone).width);
  });

  testWidgets('aba Dados do grupo em tela estreita: sem estouro e sem os campos removidos', (WidgetTester tester) async {
    await montar(tester, abaGrupo(), 320);

    expect(tester.takeException(), isNull);
    for (final String removido in <String>[
      'Pé dominante',
      'Altura (m)',
      'Peso (kg)',
      'Time anterior',
      'Tempo de experiência (anos)',
      'Grau de relação com o padrinho',
    ]) {
      expect(find.text(removido), findsNothing, reason: removido);
    }
    expect(find.text('Admissão (dd/mm/aaaa) *'), findsOneWidget);
  });

  testWidgets('contato de emergência aceita no máximo 60 caracteres', (WidgetTester tester) async {
    await montar(tester, PlayerPersonalTab(controllers: controllers, enabled: true), 1200);

    await tester.enterText(contato, 'x' * 70);
    expect(controllers.contatoEmergencia.text.length, 60);
  });

  test('escreverEm manda "" quando o contato está vazio e o texto sem espaços nas pontas', () {
    controllers.contatoEmergencia.text = '   ';
    expect(controllers.escreverEm(Jogador.novo()).contatoEmergencia, '');

    controllers.contatoEmergencia.text = '  Maria (esposa) ';
    expect(controllers.escreverEm(Jogador.novo()).contatoEmergencia, 'Maria (esposa)');
  });

  test('preencherDe carrega o contato de emergência', () {
    controllers.preencherDe(Jogador(nome: 'X', contatoEmergencia: 'Mãe'));
    expect(controllers.contatoEmergencia.text, 'Mãe');
  });
}
