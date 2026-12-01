import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/app.dart';
import 'package:gestorcana_mobile/features/expenses/data/despesa_repository.dart';
import 'package:gestorcana_mobile/features/expenses/models/despesa.dart';
import 'package:gestorcana_mobile/features/expenses/models/tipo_despesa.dart';
import 'package:gestorcana_mobile/features/expenses/providers/despesa_providers.dart';
import 'package:gestorcana_mobile/features/expenses/screens/expense_form_screen.dart';

const List<String> _mesesPt = <String>[
  'janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', //
  'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro',
];

/// MaterialApp com a MESMA configuração de idioma do GestorCanaApp.
Widget _appPtBr(Widget home) => MaterialApp(
      locale: kLocaleApp,
      supportedLocales: const <Locale>[kLocaleApp],
      localizationsDelegates: kDelegatesLocalizacao,
      home: home,
    );

class _RepoTipos extends DespesaRepository {
  _RepoTipos() : super(Dio());

  @override
  Future<List<TipoDespesa>> listarTipos() async => const <TipoDespesa>[];
}

void main() {
  testWidgets('O app está configurado em pt-BR', (WidgetTester tester) async {
    await tester.pumpWidget(const ProviderScope(child: GestorCanaApp()));
    await tester.pumpAndSettle();

    final MaterialApp app = tester.widget<MaterialApp>(find.byType(MaterialApp));
    expect(app.locale, const Locale('pt', 'BR'));
    expect(app.supportedLocales, contains(const Locale('pt', 'BR')));

    final BuildContext context = tester.element(find.text('FINANCEIRO'));
    expect(Localizations.localeOf(context), const Locale('pt', 'BR'));
    final MaterialLocalizations textos = MaterialLocalizations.of(context);
    expect(textos.cancelButtonLabel, 'Cancelar');
    expect(textos.backButtonTooltip, 'Voltar');
  });

  testWidgets('Seletor de data padrão (o da partida) sai em português', (WidgetTester tester) async {
    await tester.pumpWidget(_appPtBr(Builder(
      builder: (BuildContext context) => TextButton(
        // Mesma chamada do match_live_screen.dart: sem nenhum texto definido à mão
        onPressed: () => showDatePicker(
          context: context,
          initialDate: DateTime(2026, 3, 15),
          firstDate: DateTime(2000),
          lastDate: DateTime(2100),
        ),
        child: const Text('abrir'),
      ),
    )));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();

    expect(find.text('março de 2026'), findsOneWidget);
    expect(find.text('Cancelar'), findsOneWidget);
    expect(find.text('OK'), findsOneWidget);
    expect(find.text('Selecione a data'), findsOneWidget);
    expect(find.text('Select date'), findsNothing);

    // Modo de digitar a data: formato brasileiro
    await tester.tap(find.byIcon(Icons.edit_outlined));
    await tester.pumpAndSettle();
    expect(find.text('dd/mm/aaaa'), findsOneWidget);
  });

  testWidgets('Seletor de data das despesas: em português, com o título da tela', (WidgetTester tester) async {
    await tester.pumpWidget(ProviderScope(
      overrides: <Override>[despesaRepositoryProvider.overrideWithValue(_RepoTipos())],
      child: _appPtBr(const ExpenseFormScreen()),
    ));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('campo-data')));
    await tester.pumpAndSettle();

    final DateTime hoje = hojeEmSaoPaulo();
    expect(find.text('Data da despesa'), findsOneWidget);
    expect(find.text('${_mesesPt[hoje.month - 1]} de ${hoje.year}'), findsOneWidget);
    expect(find.text('Cancelar'), findsOneWidget);
    expect(find.text('OK'), findsOneWidget);

    // Cancelar mantém a data de hoje
    await tester.tap(find.text('Cancelar'));
    await tester.pumpAndSettle();
    expect(find.text('Nova despesa'), findsOneWidget);
  });
}
