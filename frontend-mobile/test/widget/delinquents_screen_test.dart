import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/contributions/screens/delinquents_screen.dart';
import 'package:gestorcana_mobile/features/reports/models/relatorios.dart';
import 'package:gestorcana_mobile/features/reports/providers/relatorio_providers.dart';

import '../support/relatorios_falsos.dart';

/// "Hoje" = 08/12/2026 em São Paulo: dezembro ainda não venceu (vence no dia 10).
final DateTime _dia8 = DateTime.utc(2026, 12, 8, 15);

/// "Hoje" = 11/12/2026 em São Paulo: dezembro já venceu.
final DateTime _dia11 = DateTime.utc(2026, 12, 11, 15);

const List<Inadimplente> _devedores = <Inadimplente>[
  Inadimplente(
    jogadorId: 7,
    apelido: 'Tiradentes',
    nome: 'Joaquim José da Silva Xavier',
    telefone: '(19) 99999-8888',
    mesesAbreviados: 'Set, Out, Nov',
    quantidadeMeses: 3,
    totalDevidoCentavos: 15000,
  ),
  Inadimplente(
    jogadorId: 9,
    nome: 'Beatriz Souza', // sem apelido e sem telefone
    mesesAbreviados: 'Nov',
    quantidadeMeses: 1,
    totalDevidoCentavos: 5000,
  ),
];

class _Tela {
  _Tela(this.relatorios, this.exportador, this.whatsApp);

  final RelatorioRepositoryFalso relatorios;
  final ExportadorExcelFalso exportador;

  /// Telefones que a tela mandou abrir no WhatsApp.
  final List<String> whatsApp;
}

Future<_Tela> _abrir(
  WidgetTester tester, {
  DateTime? agora,
  List<Inadimplente> devedores = _devedores,
  bool whatsAppAbre = true,
  Size tamanho = const Size(1080, 2400), // 360 dp
}) async {
  tester.view.physicalSize = tamanho;
  tester.view.devicePixelRatio = 3;
  addTearDown(tester.view.reset);

  final _Tela t = _Tela(RelatorioRepositoryFalso(inadimplentesNoAno: devedores), ExportadorExcelFalso(), <String>[]);
  await tester.pumpWidget(
    ProviderScope(
      overrides: <Override>[
        relatorioRepositoryProvider.overrideWithValue(t.relatorios),
        exportadorExcelProvider.overrideWithValue(t.exportador),
      ],
      child: MaterialApp(
        home: InadimplentesScreen(
          agora: agora ?? _dia8,
          abrirWhatsApp: (String telefone) async {
            t.whatsApp.add(telefone);
            return whatsAppAbre;
          },
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return t;
}

String _texto(WidgetTester tester, String chave) => tester.widget<Text>(find.byKey(Key(chave))).data!;

String _textoV(WidgetTester tester, String chave) => tester.widget<Text>(find.byKey(ValueKey<String>(chave))).data!;

/// Abre o campo "Até o mês" (do ano mostrado) e devolve os meses da lista.
Future<List<String>> _mesesNaLista(WidgetTester tester, int ano) async {
  await tester.tap(find.byKey(ValueKey<String>('inadimplentes-mes-$ano')));
  await tester.pumpAndSettle();
  final List<String> meses = tester
      .widgetList<DropdownMenuItem<int>>(find.byType(DropdownMenuItem<int>))
      .map((DropdownMenuItem<int> item) => (item.child as Text).data!)
      .where((String texto) => int.tryParse(texto) == null) // os itens do campo Ano ficam de fora
      .toSet()
      .toList();
  return meses;
}

void main() {
  testWidgets('Dia 08/12: abre até Novembro/2026 com a lista, o total e o rodapé', (WidgetTester tester) async {
    final _Tela t = await _abrir(tester);

    expect(t.relatorios.filtrosInadimplentes.single, const FiltroInadimplentes(ano: 2026, ateMes: 11));
    expect(find.text('2026'), findsOneWidget);
    expect(find.text('Novembro'), findsOneWidget);
    expect(find.text('Só meses vencidos: a mensalidade vence no dia 10.'), findsOneWidget);

    // Tiradentes: apelido, nome, meses e total
    expect(find.text('Tiradentes'), findsOneWidget);
    expect(find.text('Joaquim José da Silva Xavier'), findsOneWidget);
    expect(find.text('Set, Out, Nov  ·  3 meses'), findsOneWidget);
    expect(_textoV(tester, 'total-7'), 'R\$ 150,00');

    // Sem apelido: o nome no lugar (uma vez só); sem telefone: nada de botão
    expect(find.text('Beatriz Souza'), findsOneWidget);
    expect(find.text('Nov  ·  1 mês'), findsOneWidget);
    expect(find.byKey(const ValueKey<String>('telefone-9')), findsNothing);

    // Do maior para o menor, como a API devolve
    expect(tester.getTopLeft(find.text('Tiradentes')).dy, lessThan(tester.getTopLeft(find.text('Beatriz Souza')).dy));

    expect(_texto(tester, 'inadimplentes-resumo'), '2 inadimplentes até Novembro/2026');
    expect(_texto(tester, 'inadimplentes-total'), 'R\$ 200,00');
  });

  testWidgets('Dia 08/12: dezembro não aparece; em 2025 vai até dezembro', (WidgetTester tester) async {
    final _Tela t = await _abrir(tester);

    List<String> meses = await _mesesNaLista(tester, 2026);
    expect(meses, hasLength(11)); // Janeiro a Novembro
    expect(meses, containsAll(<String>['Janeiro', 'Novembro']));
    expect(meses, isNot(contains('Dezembro')));
    await tester.tap(find.text('Novembro').last);
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('inadimplentes-ano')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('2025').last);
    await tester.pumpAndSettle();
    expect(t.relatorios.filtrosInadimplentes.last, const FiltroInadimplentes(ano: 2025, ateMes: 11));

    meses = await _mesesNaLista(tester, 2025);
    expect(meses, hasLength(12));
    expect(meses, contains('Dezembro'));
    await tester.tap(find.text('Dezembro').last);
    await tester.pumpAndSettle();
    expect(t.relatorios.filtrosInadimplentes.last, const FiltroInadimplentes(ano: 2025, ateMes: 12));

    // Voltar para 2026 com dezembro escolhido: fica no último mês vencido
    await tester.tap(find.byKey(const Key('inadimplentes-ano')));
    await tester.pumpAndSettle();
    // O menu abre com 2025 na altura do campo; 2026 fica acima: rola até ele
    await tester.ensureVisible(find.text('2026').last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('2026').last);
    await tester.pumpAndSettle();
    // Nada fica guardado: voltar para (2026, até 11) busca de novo
    expect(find.text('Novembro'), findsOneWidget);
    expect(_texto(tester, 'inadimplentes-resumo'), '2 inadimplentes até Novembro/2026');
    expect(t.relatorios.filtrosInadimplentes, hasLength(4));
    expect(t.relatorios.filtrosInadimplentes.last, const FiltroInadimplentes(ano: 2026, ateMes: 11));
  });

  Inadimplente alexsandro(String meses, int quantidade) => Inadimplente(
        jogadorId: 120,
        apelido: 'Alexsandro',
        nome: 'ALEXSANDRO FANTACUSSI',
        mesesAbreviados: meses,
        quantidadeMeses: quantidade,
        totalDevidoCentavos: quantidade * 5000,
      );

  testWidgets('Atualizar busca de novo: o mês pago some da lista e do total', (WidgetTester tester) async {
    final _Tela t = await _abrir(tester, devedores: <Inadimplente>[alexsandro('Set, Out, Nov', 3)]);
    expect(find.text('Set, Out, Nov  ·  3 meses'), findsOneWidget);

    // Setembro foi pago em outro aparelho com a tela aberta
    t.relatorios.inadimplentesNoAno = <Inadimplente>[alexsandro('Out, Nov', 2)];
    await tester.tap(find.byKey(const Key('inadimplentes-atualizar')));
    await tester.pumpAndSettle();

    expect(find.text('Out, Nov  ·  2 meses'), findsOneWidget);
    expect(_texto(tester, 'inadimplentes-total'), 'R\$ 100,00');
    expect(t.relatorios.filtrosInadimplentes, hasLength(2));
  });

  testWidgets('Reabrir a tela sempre busca de novo (estorno feito entre uma e outra)', (WidgetTester tester) async {
    final RelatorioRepositoryFalso relatorios = RelatorioRepositoryFalso();
    await tester.pumpWidget(
      ProviderScope(
        overrides: <Override>[relatorioRepositoryProvider.overrideWithValue(relatorios)],
        child: MaterialApp(
          home: Builder(
            builder: (BuildContext context) => TextButton(
              onPressed: () => Navigator.of(context)
                  .push(MaterialPageRoute<void>(builder: (_) => InadimplentesScreen(agora: _dia8))),
              child: const Text('abrir'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();
    expect(find.text('Nenhum inadimplente até Novembro/2026.'), findsOneWidget);
    await tester.pageBack();
    await tester.pumpAndSettle();

    relatorios.inadimplentesNoAno = <Inadimplente>[alexsandro('Out, Nov', 2)];
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();
    expect(find.text('Out, Nov  ·  2 meses'), findsOneWidget);
    expect(relatorios.filtrosInadimplentes, hasLength(2));
  });

  testWidgets('Dia 11/12: dezembro já venceu e é o padrão', (WidgetTester tester) async {
    final _Tela t = await _abrir(tester, agora: _dia11);
    expect(t.relatorios.filtrosInadimplentes.single, const FiltroInadimplentes(ano: 2026, ateMes: 12));
    expect(find.text('Dezembro'), findsOneWidget);
  });

  testWidgets('Tocar no telefone abre o WhatsApp do jogador', (WidgetTester tester) async {
    final _Tela t = await _abrir(tester);

    await tester.tap(find.byKey(const ValueKey<String>('telefone-7')));
    await tester.pumpAndSettle();

    expect(t.whatsApp, <String>['(19) 99999-8888']);
    expect(find.byType(AlertDialog), findsNothing);
  });

  testWidgets('WhatsApp não abriu: aviso com o telefone', (WidgetTester tester) async {
    await _abrir(tester, whatsAppAbre: false);

    await tester.tap(find.byKey(const ValueKey<String>('telefone-7')));
    await tester.pumpAndSettle();

    expect(find.text('Não foi possível abrir o WhatsApp para (19) 99999-8888.'), findsOneWidget);
  });

  testWidgets('Exportar Excel baixa o mesmo filtro e abre o compartilhar', (WidgetTester tester) async {
    final _Tela t = await _abrir(tester);

    await tester.tap(find.byKey(const Key('exportar-excel')));
    await tester.pumpAndSettle();

    expect(t.relatorios.downloads, <String>['inadimplentes Inadimplentes_ate_2026-11.xlsx']);
    expect(t.exportador.compartilhados, <String>['Inadimplentes_ate_2026-11.xlsx']);
  });

  testWidgets('Ninguém devendo: aviso e rodapé zerado', (WidgetTester tester) async {
    await _abrir(tester, devedores: const <Inadimplente>[]);

    expect(find.text('Nenhum inadimplente até Novembro/2026.'), findsOneWidget);
    expect(_texto(tester, 'inadimplentes-resumo'), 'Nenhum inadimplente até Novembro/2026');
    expect(_texto(tester, 'inadimplentes-total'), 'R\$ 0,00');
  });

  testWidgets('Celular pequeno (320 dp) com 12 meses em aberto: nada estoura', (WidgetTester tester) async {
    await _abrir(
      tester,
      tamanho: const Size(960, 1704), // 320 x 568 lógicos
      devedores: const <Inadimplente>[
        Inadimplente(
          jogadorId: 1,
          apelido: 'Apelido muito comprido de jogador',
          nome: 'Nome Completo Muito Comprido Para Caber Na Linha',
          telefone: '(19) 99999-8888',
          mesesAbreviados: 'Jan, Fev, Mar, Abr, Mai, Jun, Jul, Ago, Set, Out, Nov, Dez',
          quantidadeMeses: 12,
          totalDevidoCentavos: 987654321,
        ),
      ],
    );
    expect(find.byKey(const ValueKey<String>('total-1')), findsOneWidget);
    expect(find.byKey(const Key('exportar-excel')), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
