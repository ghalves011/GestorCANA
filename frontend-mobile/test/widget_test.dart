// Teste de fumaça do app: sobe o widget raiz de verdade (GestorCanaApp, com o
// roteador e o tema) e confere que ele abre na tela inicial com o menu.
// Não acessa a rede: a tela inicial só monta os botões do menu.

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:gestorcana_mobile/app.dart';

void main() {
  testWidgets('O app abre na tela inicial com o menu principal', (WidgetTester tester) async {
    await tester.pumpWidget(const ProviderScope(child: GestorCanaApp()));
    await tester.pumpAndSettle();

    final MaterialApp app = tester.widget<MaterialApp>(find.byType(MaterialApp));
    expect(app.title, 'GestorCANA');

    expect(find.text('CADASTRO'), findsOneWidget);
    expect(find.text('CONTRIBUIÇÃO'), findsOneWidget);
    expect(find.text('PARTIDAS'), findsOneWidget);
    expect(find.text('ESTATÍSTICAS'), findsOneWidget);
  });
}
