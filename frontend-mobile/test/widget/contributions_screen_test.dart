import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/core/network/api_exception.dart';
import 'package:gestorcana_mobile/features/contributions/data/contribuicao_repository.dart';
import 'package:gestorcana_mobile/features/contributions/models/contribuicao_linha.dart';
import 'package:gestorcana_mobile/features/contributions/providers/contribuicao_providers.dart';
import 'package:gestorcana_mobile/features/contributions/screens/contributions_screen.dart';
import 'package:gestorcana_mobile/features/contributions/widgets/month_cell.dart';
import 'package:gestorcana_mobile/features/contributions/screens/delinquents_screen.dart';
import 'package:gestorcana_mobile/features/matches/providers/partida_providers.dart';
import 'package:gestorcana_mobile/features/reports/providers/relatorio_providers.dart';

import '../support/relatorios_falsos.dart';
import '../support/temporadas_falsas.dart';

const String kNomeLongo = 'Joaquim José da Silva Xavier dos Santos Oliveira Júnior';

MesContribuicao _mes(int mes, SituacaoContribuicao s, {int desconto = 0}) {
  final int devido = 5000 - desconto;
  return MesContribuicao(
    mes: mes,
    situacao: s,
    mensalidadeCentavos: 5000,
    descontoCentavos: desconto,
    valorDevidoCentavos: devido,
    valorCentavos: s == SituacaoContribuicao.dm ? 0 : (s == SituacaoContribuicao.pago ? devido : 5000),
    divida: s == SituacaoContribuicao.pendente && devido > 0,
    descontoIntegral: desconto > 0 && devido == 0,
  );
}

/// Jan pendente, Fev pago, Mar D.M, Abr pendente com R$ 20 de desconto, Mai Desc. 100%, Dez sem cobrança.
List<MesContribuicao?> _meses() => <MesContribuicao?>[
      _mes(1, SituacaoContribuicao.pendente),
      _mes(2, SituacaoContribuicao.pago),
      _mes(3, SituacaoContribuicao.dm),
      _mes(4, SituacaoContribuicao.pendente, desconto: 2000),
      _mes(5, SituacaoContribuicao.pago, desconto: 5000),
      for (int m = 6; m <= 11; m++) _mes(m, SituacaoContribuicao.pendente),
      null,
    ];

/// Repository falso: nada de rede; guarda o que a tela mandou.
class _RepoFalso extends ContribuicaoRepository {
  _RepoFalso() : super(Dio());

  final List<String> chamadas = <String>[];
  final List<int> anosConsultados = <int>[];
  ApiException? erro;

  @override
  Future<List<ContribuicaoLinha>> listarMatriz({required int ano, String busca = ''}) async {
    anosConsultados.add(ano);
    return <ContribuicaoLinha>[
      ContribuicaoLinha(jogadorId: 1, nome: 'Tiradentes', apelido: 'Tiradentes', nomeCompleto: kNomeLongo, meses: _meses()),
      ContribuicaoLinha(jogadorId: 2, nome: 'Bia', apelido: 'Bia', nomeCompleto: 'Beatriz Souza', meses: _meses()),
    ];
  }

  @override
  Future<void> marcarDm({required int jogadorId, required int mes, required int ano}) async {
    chamadas.add('marcarDm $jogadorId $mes');
    if (erro != null) throw erro!;
  }

  @override
  Future<void> removerDm({required int jogadorId, required int mes, required int ano}) async =>
      chamadas.add('removerDm $jogadorId $mes');

  @override
  Future<void> aplicarDesconto({
    required int jogadorId,
    required int mes,
    required int ano,
    required int descontoCentavos,
  }) async =>
      chamadas.add('desconto $jogadorId $mes $descontoCentavos');

  @override
  Future<void> removerDesconto({required int jogadorId, required int mes, required int ano}) async =>
      chamadas.add('removerDesconto $jogadorId $mes');
}

/// Abre a tela numa largura de celular (360 dp).
Future<_RepoFalso> _abrir(
  WidgetTester tester, {
  Size tamanho = const Size(1080, 2400),
  TemporadaRepositoryFalso? temporadas,
}) async {
  tester.view.physicalSize = tamanho;
  tester.view.devicePixelRatio = 3;
  addTearDown(tester.view.reset);

  final _RepoFalso repo = _RepoFalso();
  await tester.pumpWidget(
    ProviderScope(
      overrides: <Override>[
        contribuicaoRepositoryProvider.overrideWithValue(repo),
        relatorioRepositoryProvider.overrideWithValue(RelatorioRepositoryFalso()),
        temporadaRepositoryProvider.overrideWithValue(temporadas ?? TemporadaRepositoryFalso.depoisDaVirada()),
      ],
      child: const MaterialApp(home: ContributionsScreen()),
    ),
  );
  await tester.pumpAndSettle();
  return repo;
}

Finder _celula(int jogadorId, String mesAbrev) {
  // As linhas vêm em ordem do texto exibido; cada linha tem 12 MonthCell
  final Finder linha = find.ancestor(
    of: find.byKey(ValueKey<String>('nome-$jogadorId')),
    matching: find.byType(Column),
  ).first;
  return find.descendant(of: linha, matching: find.widgetWithText(MonthCell, mesAbrev));
}

void main() {
  testWidgets('Filtro: abre na vigente da API e oferece o ano seguinte, para gerar o lote', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester, temporadas: TemporadaRepositoryFalso.antesDaVirada());
    expect(repo.anosConsultados, <int>[2026]);

    await tester.tap(find.byKey(const Key('filtro-temporada')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('2027').last);
    await tester.pumpAndSettle();
    expect(repo.anosConsultados.last, 2027);
  });

  testWidgets('Ano encerrado: sem aviso de somente leitura e com as ações liberadas', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester);
    expect(repo.anosConsultados, <int>[2027]);

    await escolherTemporada(tester, '2026 (encerrada)');
    expect(repo.anosConsultados.last, 2026);
    expect(find.textContaining('somente leitura'), findsNothing);

    await tester.longPress(_celula(1, 'Jan'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Marcar como D.M'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(repo.chamadas, <String>['marcarDm 1 1']);
  });

  testWidgets('Seletor Apelido/Nome: padrão Apelido; nome longo cortado com "…" sem empurrar os meses',
      (WidgetTester tester) async {
    await _abrir(tester);

    expect(find.text('Apelido'), findsOneWidget);
    expect(find.text('Nome'), findsOneWidget);
    expect(find.text('Tiradentes'), findsOneWidget);

    await tester.tap(find.text('Nome'));
    await tester.pumpAndSettle();

    final Finder nome = find.byKey(const ValueKey<String>('nome-1'));
    final Text texto = tester.widget<Text>(nome);
    expect(texto.data, kNomeLongo);
    expect(texto.maxLines, 1);
    expect(texto.overflow, TextOverflow.ellipsis);

    // O texto realmente não coube e foi cortado (o "…" é desenhado pelo TextOverflow.ellipsis)
    final RenderParagraph paragrafo = tester.renderObject<RenderParagraph>(
      find.descendant(of: nome, matching: find.byType(RichText)),
    );
    expect(paragrafo.didExceedMaxLines, isTrue);
    expect(tester.getSize(nome).width, lessThanOrEqualTo(360));

    // Os meses têm a mesma largura e posição nas duas linhas (nome longo e curto)
    for (final String mes in <String>['Jan', 'Jun', 'Dez']) {
      final Rect longo = tester.getRect(_celula(1, mes));
      final Rect curto = tester.getRect(_celula(2, mes));
      expect(longo.width, MonthCell.largura);
      expect(curto.width, MonthCell.largura);
      expect(longo.left, curto.left, reason: '$mes não pode ser empurrado pelo nome longo');
    }
    expect(tester.takeException(), isNull);

    // Tooltip mostra o texto completo e o outro valor
    final Tooltip dica = tester.widget<Tooltip>(find.ancestor(of: nome, matching: find.byType(Tooltip)).first);
    expect(dica.message, contains(kNomeLongo));
    expect(dica.message, contains('Apelido: Tiradentes'));
  });

  testWidgets('Identificação visual de D.M, desconto e Desc. 100%', (WidgetTester tester) async {
    await _abrir(tester);
    expect(find.descendant(of: _celula(1, 'Mar'), matching: find.text('D.M')), findsOneWidget);
    expect(find.descendant(of: _celula(1, 'Abr'), matching: find.text('R\$ 30,00')), findsOneWidget);
    expect(find.descendant(of: _celula(1, 'Mai'), matching: find.text('Desc. 100%')), findsOneWidget);
  });

  testWidgets('Toque longo em mês PENDENTE: marcar D.M chama a API', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester);

    await tester.longPress(_celula(1, 'Jan'));
    await tester.pumpAndSettle();

    expect(tester.widget<ListTile>(find.widgetWithText(ListTile, 'Marcar como D.M')).enabled, isTrue);
    expect(tester.widget<ListTile>(find.widgetWithText(ListTile, 'Remover D.M')).enabled, isFalse);
    expect(tester.widget<ListTile>(find.widgetWithText(ListTile, 'Aplicar desconto')).enabled, isTrue);
    expect(tester.widget<ListTile>(find.widgetWithText(ListTile, 'Alterar desconto')).enabled, isFalse);

    await tester.tap(find.text('Marcar como D.M'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();

    expect(repo.chamadas, <String>['marcarDm 1 1']);
    expect(find.text('Mês marcado como D.M.'), findsOneWidget);
  });

  testWidgets('Toque longo em mês PAGO: tudo desabilitado e o motivo', (WidgetTester tester) async {
    await _abrir(tester);
    await tester.longPress(_celula(1, 'Fev'));
    await tester.pumpAndSettle();

    for (final String opcao in <String>[
      'Marcar como D.M', 'Remover D.M', 'Aplicar desconto', 'Alterar desconto', 'Remover desconto',
    ]) {
      expect(tester.widget<ListTile>(find.widgetWithText(ListTile, opcao)).enabled, isFalse, reason: opcao);
    }
    expect(find.textContaining('estorne o pagamento'), findsOneWidget);
  });

  testWidgets('Toque longo em mês D.M: só remover D.M', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester);
    await tester.longPress(_celula(1, 'Mar'));
    await tester.pumpAndSettle();

    expect(tester.widget<ListTile>(find.widgetWithText(ListTile, 'Aplicar desconto')).enabled, isFalse);
    await tester.tap(find.text('Remover D.M'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(repo.chamadas, <String>['removerDm 1 3']);
  });

  testWidgets('Desconto: maior que a mensalidade é recusado na tela; valor válido vai para a API',
      (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester);
    await tester.longPress(_celula(1, 'Jan'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Aplicar desconto'));
    await tester.pumpAndSettle();

    // Campo vazio
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(find.text('Informe o valor do desconto.'), findsOneWidget);

    // A máscara preenche pelos centavos: 6000 -> 60,00
    await tester.enterText(find.byKey(const Key('campoDesconto')), '6000');
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(find.text('O desconto não pode ser maior que a mensalidade (R\$ 50,00).'), findsOneWidget);
    expect(repo.chamadas, isEmpty);

    await tester.enterText(find.byKey(const Key('campoDesconto')), '2000');
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(repo.chamadas, <String>['desconto 1 1 2000']);
  });

  testWidgets('Desconto de 100% pede confirmação extra', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester);
    await tester.longPress(_celula(1, 'Jan'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Aplicar desconto'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('campoDesconto')), '5000');
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(find.text('Desconto de 100%'), findsOneWidget);
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(repo.chamadas, <String>['desconto 1 1 5000']);
  });

  testWidgets('Desconto existente: alterar e remover', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester);
    await tester.longPress(_celula(1, 'Abr'));
    await tester.pumpAndSettle();
    expect(tester.widget<ListTile>(find.widgetWithText(ListTile, 'Aplicar desconto')).enabled, isFalse);
    await tester.tap(find.text('Remover desconto'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(repo.chamadas, <String>['removerDesconto 1 4']);
  });

  testWidgets('Recusa da API (409) aparece com a mensagem dela', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester);
    repo.erro = ApiException('D.M só pode ser marcado em mês pendente. Estorne o pagamento antes.', statusCode: 409);
    await tester.longPress(_celula(1, 'Jan'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Marcar como D.M'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Confirmar'));
    await tester.pumpAndSettle();
    expect(find.text('D.M só pode ser marcado em mês pendente. Estorne o pagamento antes.'), findsOneWidget);
  });

  testWidgets('Botão Inadimplentes abre o relatório', (WidgetTester tester) async {
    await _abrir(tester);
    await tester.tap(find.byKey(const Key('botao-inadimplentes')));
    await tester.pumpAndSettle();
    expect(find.byType(InadimplentesScreen), findsOneWidget);
    expect(find.text('Até o mês'), findsOneWidget);
  });

  testWidgets('Celular pequeno (320 dp): o botão Inadimplentes não estoura a largura', (WidgetTester tester) async {
    await _abrir(tester, tamanho: const Size(960, 1704));
    expect(find.byKey(const Key('botao-inadimplentes')), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
