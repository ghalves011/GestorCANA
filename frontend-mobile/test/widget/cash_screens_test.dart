import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/core/network/api_exception.dart';
import 'package:gestorcana_mobile/features/cash/data/caixa_repository.dart';
import 'package:gestorcana_mobile/features/cash/models/caixa.dart';
import 'package:gestorcana_mobile/features/cash/providers/caixa_providers.dart';
import 'package:gestorcana_mobile/features/cash/screens/accountability_screen.dart';
import 'package:gestorcana_mobile/features/cash/screens/cash_screen.dart';
import 'package:gestorcana_mobile/features/home/screens/finance_menu_screen.dart';
import 'package:gestorcana_mobile/features/reports/providers/relatorio_providers.dart';

import '../support/relatorios_falsos.dart';

/// "Hoje" = 04/12/2026 em São Paulo.
final DateTime _agora = DateTime.utc(2026, 12, 4, 13);

const String _textoNovembro = '*Prestação de Contas – Novembro/2026* 🔵🔴\n\n✅ Adimplentes: 24\n❌ Inadimplentes: 22';

/// Repository falso: nada de rede; guarda o que a tela pediu.
class _RepoFalso extends CaixaRepository {
  _RepoFalso({this.saldoCentavos = -182000}) : super(Dio());

  final int saldoCentavos;
  final List<int> anosPedidos = <int>[];
  final List<MesReferencia> mesesPedidos = <MesReferencia>[];
  ApiException? erroNaPrestacao;

  @override
  Future<SaldoCaixa> saldo() async =>
      SaldoCaixa(entradasCentavos: 1970000, saidasCentavos: 1970000 - saldoCentavos, saldoCentavos: saldoCentavos);

  @override
  Future<ResumoCaixa> resumo(int ano) async {
    anosPedidos.add(ano);
    int acumulado = 0;
    final List<MesCaixa> meses = <MesCaixa>[];
    for (int m = 1; m <= 12; m++) {
      final int entradas = m == 6 ? 1395000 : 0;
      final int saidas = m == 7 ? 152000 : 0;
      acumulado += entradas - saidas;
      meses.add(MesCaixa(
        mes: m,
        nomeMes: nomesDosMeses[m - 1],
        entradasCentavos: entradas,
        saidasCentavos: saidas,
        saldoMesCentavos: entradas - saidas,
        saldoAcumuladoCentavos: acumulado,
      ));
    }
    return ResumoCaixa(
      ano: ano,
      saldoAnteriorCentavos: 0,
      meses: meses,
      totalEntradasCentavos: 1395000,
      totalSaidasCentavos: 152000,
      saldoAnoCentavos: 1243000,
      saldoFinalCentavos: 1243000,
    );
  }

  @override
  Future<PrestacaoContas> prestacaoContas({required int ano, required int mes}) async {
    mesesPedidos.add(MesReferencia(ano, mes));
    if (erroNaPrestacao != null) throw erroNaPrestacao!;
    final String ref = MesReferencia(ano, mes).rotulo;
    return PrestacaoContas(
      ano: ano,
      mes: mes,
      referencia: ref,
      adimplentes: 24,
      inadimplentes: 22,
      dm: 3,
      texto: mes == 11 ? _textoNovembro : '*Prestação de Contas – $ref* 🔵🔴',
    );
  }
}

Future<_RepoFalso> _abrir(WidgetTester tester, Widget tela, {_RepoFalso? repo}) async {
  tester.view.physicalSize = const Size(1080, 2400);
  tester.view.devicePixelRatio = 2.5; // celular comum: 432 x 960 lógicos
  addTearDown(tester.view.reset);
  final _RepoFalso r = repo ?? _RepoFalso();
  await tester.pumpWidget(
    ProviderScope(
      overrides: <Override>[caixaRepositoryProvider.overrideWithValue(r)],
      child: MaterialApp(home: tela),
    ),
  );
  await tester.pumpAndSettle();
  return r;
}

void main() {
  testWidgets('Menu Financeiro tem o botão Caixa', (WidgetTester tester) async {
    await tester.pumpWidget(const MaterialApp(home: FinanceMenuScreen()));
    expect(find.text('CONTRIBUIÇÕES'), findsOneWidget);
    expect(find.text('DESPESAS'), findsOneWidget);
    expect(find.text('CAIXA'), findsOneWidget);
  });

  group('Tela do Caixa', () {
    testWidgets('Saldo negativo em vermelho, no ano atual', (WidgetTester tester) async {
      final _RepoFalso repo = await _abrir(tester, CashScreen(agora: _agora));

      final Text saldo = tester.widget<Text>(find.byKey(const Key('caixa-saldo')));
      expect(saldo.data, '-R\$ 1.820,00');
      expect(saldo.style?.color, corSaldoNegativo);
      expect(saldo.style?.fontWeight, FontWeight.bold);
      expect(find.text('2026'), findsOneWidget);
      expect(repo.anosPedidos, <int>[2026]);
    });

    testWidgets('Saldo positivo em verde', (WidgetTester tester) async {
      await _abrir(tester, CashScreen(agora: _agora), repo: _RepoFalso(saldoCentavos: 50000));
      final Text saldo = tester.widget<Text>(find.byKey(const Key('caixa-saldo')));
      expect(saldo.data, 'R\$ 500,00');
      expect(saldo.style?.color, corSaldoPositivo);
    });

    testWidgets('Resumo em cartões: 12 meses, acumulado e total do ano', (WidgetTester tester) async {
      await _abrir(tester, CashScreen(agora: _agora));

      expect(find.byKey(const Key('caixa-mes-1')), findsOneWidget);
      await tester.scrollUntilVisible(find.byKey(const Key('caixa-mes-7')), 200);
      final Finder julho = find.byKey(const Key('caixa-mes-7'));
      expect(find.descendant(of: julho, matching: find.text('Julho')), findsOneWidget);
      expect(find.descendant(of: julho, matching: find.text('-R\$ 1.520,00')), findsOneWidget);
      expect(find.descendant(of: julho, matching: find.text('Saídas R\$ 1.520,00')), findsOneWidget);
      expect(find.descendant(of: julho, matching: find.textContaining('Acumulado', findRichText: true)), findsOneWidget);

      await tester.scrollUntilVisible(find.byKey(const Key('caixa-total')), 200);
      expect(find.text('Total 2026'), findsOneWidget);
      expect(find.text('Saldo em 31/12/2026: R\$ 12.430,00'), findsOneWidget);
      expect(find.textContaining('As entradas contam no mês de referência da mensalidade'), findsOneWidget);
      expect(find.textContaining('regime de caixa'), findsNothing);
    });

    testWidgets('Trocar o ano busca o resumo daquele ano', (WidgetTester tester) async {
      final _RepoFalso repo = await _abrir(tester, CashScreen(agora: _agora));
      await tester.tap(find.byKey(const Key('caixa-ano-anterior')));
      await tester.pumpAndSettle();
      expect(find.text('2025'), findsOneWidget);
      expect(repo.anosPedidos, <int>[2026, 2025]);
    });

    testWidgets('Botão Prestação de contas abre a tela da prestação', (WidgetTester tester) async {
      await _abrir(tester, CashScreen(agora: _agora));
      await tester.tap(find.byKey(const Key('caixa-prestacao')));
      await tester.pumpAndSettle();
      expect(find.byType(AccountabilityScreen), findsOneWidget);
    });
  });

  testWidgets('Celular pequeno (320 dp): Caixa e Prestação sem estourar a largura', (WidgetTester tester) async {
    final _RepoFalso repo = _RepoFalso(saldoCentavos: -987654321); // -R\$ 9.876.543,21
    tester.view.physicalSize = const Size(640, 1136);
    tester.view.devicePixelRatio = 2; // 320 x 568 lógicos
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        overrides: <Override>[caixaRepositoryProvider.overrideWithValue(repo)],
        child: MaterialApp(home: CashScreen(agora: _agora)),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('caixa-saldo')), findsOneWidget);
    await tester.scrollUntilVisible(find.byKey(const Key('caixa-total')), 200);

    await tester.tap(find.byKey(const Key('caixa-prestacao')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('prestacao-texto')), findsOneWidget);
    expect(find.text('Compartilhar'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  group('Prestação de contas', () {
    testWidgets('Só meses finalizados: abre em Novembro/2026 e dezembro não aparece', (WidgetTester tester) async {
      final _RepoFalso repo = await _abrir(tester, AccountabilityScreen(agora: _agora));

      expect(repo.mesesPedidos, <MesReferencia>[const MesReferencia(2026, 11)]);
      expect(find.text('Novembro/2026'), findsOneWidget);

      await tester.tap(find.byKey(const Key('prestacao-mes')));
      await tester.pumpAndSettle();
      expect(find.text('Dezembro/2026'), findsNothing);
      expect(find.text('Outubro/2026'), findsWidgets);
    });

    testWidgets('Texto da API num campo editável; Copiar leva o texto editado', (WidgetTester tester) async {
      String? copiado;
      tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(SystemChannels.platform, (MethodCall call) async {
        if (call.method == 'Clipboard.setData') {
          copiado = (call.arguments as Map<dynamic, dynamic>)['text'] as String?;
        }
        return null;
      });
      addTearDown(() => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(SystemChannels.platform, null));

      await _abrir(tester, AccountabilityScreen(agora: _agora));
      final Finder campo = find.byKey(const Key('prestacao-texto'));
      expect(tester.widget<TextField>(campo).controller!.text, _textoNovembro);
      expect(tester.widget<TextField>(campo).readOnly, isFalse);

      await tester.enterText(campo, '$_textoNovembro\nObs.: reunião sábado.');
      await tester.tap(find.byKey(const Key('prestacao-copiar')));
      await tester.pumpAndSettle();

      expect(copiado, '$_textoNovembro\nObs.: reunião sábado.');
      expect(find.text('Texto copiado, é só colar no WhatsApp'), findsOneWidget);
    });

    testWidgets('Compartilhar manda o texto editado pelo share_plus', (WidgetTester tester) async {
      final List<MethodCall> chamadas = <MethodCall>[];
      const MethodChannel canal = MethodChannel('dev.fluttercommunity.plus/share');
      tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(canal, (MethodCall call) async {
        chamadas.add(call);
        return 'dev.fluttercommunity.plus/share/unavailable';
      });
      addTearDown(() => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(canal, null));

      await _abrir(tester, AccountabilityScreen(agora: _agora));
      await tester.enterText(find.byKey(const Key('prestacao-texto')), 'Texto alterado 🔵🔴');
      await tester.tap(find.byKey(const Key('prestacao-compartilhar')));
      await tester.pumpAndSettle();

      expect(chamadas, hasLength(1));
      expect((chamadas.single.arguments as Map<dynamic, dynamic>)['text'], 'Texto alterado 🔵🔴');
    });

    testWidgets('Trocar de mês com o texto editado pede confirmação (cancelar mantém)', (WidgetTester tester) async {
      final _RepoFalso repo = await _abrir(tester, AccountabilityScreen(agora: _agora));
      await tester.enterText(find.byKey(const Key('prestacao-texto')), 'editado');

      await tester.tap(find.byKey(const Key('prestacao-mes')));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Outubro/2026').last);
      await tester.pumpAndSettle();
      expect(find.text('Descartar alterações?'), findsOneWidget);
      await tester.tap(find.text('Cancelar'));
      await tester.pumpAndSettle();

      expect(repo.mesesPedidos, hasLength(1));
      expect(tester.widget<TextField>(find.byKey(const Key('prestacao-texto'))).controller!.text, 'editado');
    });

    testWidgets('Erro da API (ex.: chave ausente) aparece e desliga os botões', (WidgetTester tester) async {
      final _RepoFalso repo = _RepoFalso()..erroNaPrestacao = ApiException('Esta ação exige a chave de acesso.');
      await _abrir(tester, AccountabilityScreen(agora: _agora), repo: repo);

      expect(find.text('Esta ação exige a chave de acesso.'), findsOneWidget);
      expect(tester.widget<ButtonStyleButton>(find.byKey(const Key('prestacao-copiar'))).onPressed, isNull);
      expect(tester.widget<ButtonStyleButton>(find.byKey(const Key('prestacao-compartilhar'))).onPressed, isNull);
    });
  });

  testWidgets('Caixa: Exportar Excel baixa o resumo do ano escolhido e abre o compartilhar', (WidgetTester tester) async {
    tester.view.physicalSize = const Size(1080, 2400);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    final RelatorioRepositoryFalso relatorios = RelatorioRepositoryFalso();
    final ExportadorExcelFalso exportador = ExportadorExcelFalso();
    await tester.pumpWidget(
      ProviderScope(
        overrides: <Override>[
          caixaRepositoryProvider.overrideWithValue(_RepoFalso()),
          relatorioRepositoryProvider.overrideWithValue(relatorios),
          exportadorExcelProvider.overrideWithValue(exportador),
        ],
        child: MaterialApp(home: CashScreen(agora: _agora)),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('exportar-excel')));
    await tester.pumpAndSettle();

    expect(relatorios.downloads, <String>['caixa Caixa_2026.xlsx']);
    expect(exportador.compartilhados, <String>['Caixa_2026.xlsx']);
  });
}
