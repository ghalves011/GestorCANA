import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/core/network/api_exception.dart';
import 'package:gestorcana_mobile/core/utils/date_format_utils.dart';
import 'package:gestorcana_mobile/features/expenses/data/despesa_repository.dart';
import 'package:gestorcana_mobile/features/expenses/models/despesa.dart';
import 'package:gestorcana_mobile/features/expenses/models/tipo_despesa.dart';
import 'package:gestorcana_mobile/features/expenses/providers/despesa_providers.dart';
import 'package:gestorcana_mobile/features/expenses/screens/expense_form_screen.dart';
import 'package:gestorcana_mobile/features/expenses/screens/expense_search_screen.dart';
import 'package:gestorcana_mobile/features/home/screens/finance_menu_screen.dart';
import 'package:gestorcana_mobile/features/reports/providers/relatorio_providers.dart';

import '../support/relatorios_falsos.dart';

/// Repository falso: nada de rede; guarda o que a tela mandou.
class _RepoFalso extends DespesaRepository {
  _RepoFalso() : super(Dio());

  final List<Despesa> gravadas = <Despesa>[
    Despesa(
      id: 1,
      nome: 'Bolas',
      data: DateTime(2026, 12, 1),
      tipo: 'MATERIAL_ESPORTIVO',
      tipoRotulo: 'Material esportivo',
      quantidade: 3,
      valorUnitarioCentavos: 12000,
    ),
    Despesa(
      id: 2,
      nome: 'Água',
      data: DateTime(2026, 12, 2), // a mais recente: vem primeiro na tela
      tipo: 'BEBIDAS_ALIMENTACAO',
      tipoRotulo: 'Bebidas e alimentação',
      quantidade: 2,
      valorUnitarioCentavos: 550,
    ),
  ];
  Map<String, dynamic>? ultimoCorpo;
  int? ultimoIdSalvo;
  int? excluido;
  ApiException? erroAoSalvar;

  @override
  Future<List<TipoDespesa>> listarTipos() async => const <TipoDespesa>[
        TipoDespesa(valor: 'MATERIAL_ESPORTIVO', rotulo: 'Material esportivo'),
        TipoDespesa(valor: 'BEBIDAS_ALIMENTACAO', rotulo: 'Bebidas e alimentação'),
        TipoDespesa(valor: 'OUTROS', rotulo: 'Outros'),
      ];

  @override
  Future<List<Despesa>> listar({required DateTime inicio, required DateTime fim}) async => gravadas;

  @override
  Future<Despesa?> obterPorId(int id) async => gravadas.where((Despesa d) => d.id == id).firstOrNull;

  @override
  Future<Despesa> salvar({int? id, required Map<String, dynamic> corpo}) async {
    ultimoCorpo = corpo;
    ultimoIdSalvo = id;
    if (erroAoSalvar != null) throw erroAoSalvar!;
    // Devolve como a API: total calculado lá
    return Despesa(
      id: id ?? 99,
      nome: corpo['nome'] as String,
      data: DateTime(2026, 12, 1),
      tipo: corpo['tipo'] as String,
      quantidade: corpo['quantidade'] as int,
      valorUnitarioCentavos: ((corpo['valorUnitario'] as num) * 100).round(),
    );
  }

  @override
  Future<void> excluir(int id) async => excluido = id;
}

/// As telas abertas num teste: o cadastro, os relatórios e o exportador falsos.
class _Falsos {
  _Falsos(this.repo)
      : relatorios = RelatorioRepositoryFalso(despesasGravadas: () => repo.gravadas),
        exportador = ExportadorExcelFalso();

  final _RepoFalso repo;
  final RelatorioRepositoryFalso relatorios;
  final ExportadorExcelFalso exportador;
}

Future<_Falsos> _abrirComRelatorios(WidgetTester tester, Widget tela) async {
  tester.view.physicalSize = const Size(1200, 2400);
  tester.view.devicePixelRatio = 2;
  addTearDown(tester.view.reset);

  final _Falsos f = _Falsos(_RepoFalso());
  await tester.pumpWidget(
    ProviderScope(
      overrides: <Override>[
        despesaRepositoryProvider.overrideWithValue(f.repo),
        relatorioRepositoryProvider.overrideWithValue(f.relatorios),
        exportadorExcelProvider.overrideWithValue(f.exportador),
      ],
      child: MaterialApp(home: tela),
    ),
  );
  await tester.pumpAndSettle();
  return f;
}

Future<_RepoFalso> _abrir(WidgetTester tester, Widget tela) async => (await _abrirComRelatorios(tester, tela)).repo;

Finder _campo(String chave) => find.byKey(Key(chave));

String _textoDo(WidgetTester tester, String chave) =>
    tester.widget<TextField>(_campo(chave)).controller!.text;

Future<void> _escolherTipo(WidgetTester tester, String rotulo) async {
  await tester.tap(find.byType(DropdownButtonFormField<String>));
  await tester.pumpAndSettle();
  await tester.tap(find.text(rotulo).last);
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('Menu Financeiro tem Contribuições e Despesas', (WidgetTester tester) async {
    await tester.pumpWidget(const MaterialApp(home: FinanceMenuScreen()));
    expect(find.text('CONTRIBUIÇÕES'), findsOneWidget);
    expect(find.text('DESPESAS'), findsOneWidget);
  });

  testWidgets('Formulário abre numa despesa nova, em branco, com a data de hoje', (WidgetTester tester) async {
    await _abrir(tester, const ExpenseFormScreen());

    expect(find.text('Nova despesa'), findsOneWidget);
    expect(find.byTooltip('Excluir'), findsNothing);
    expect(_textoDo(tester, 'campo-nome'), isEmpty);
    expect(_textoDo(tester, 'campo-quantidade'), isEmpty);
    expect(_textoDo(tester, 'campo-valor'), isEmpty);
    expect(find.text(DateFormatUtils.paraUsuario(hojeEmSaoPaulo())), findsOneWidget);
    expect(find.text('Selecione o tipo'), findsOneWidget);
    expect(find.text('R\$ —'), findsOneWidget);
  });

  testWidgets('Campos de texto sem sugestões do teclado nem preenchimento automático', (WidgetTester tester) async {
    await _abrir(tester, const ExpenseFormScreen());
    for (final String chave in <String>['campo-nome', 'campo-quantidade', 'campo-valor', 'campo-descricao']) {
      final TextField campo = tester.widget<TextField>(_campo(chave));
      expect(campo.enableSuggestions, isFalse, reason: chave);
      expect(campo.autocorrect, isFalse, reason: chave);
      expect(campo.autofillHints, isNull, reason: chave);
    }
  });

  testWidgets('RF16: total calculado enquanto digita (3 × R\$ 120,00 = R\$ 360,00)', (WidgetTester tester) async {
    await _abrir(tester, const ExpenseFormScreen());
    await tester.enterText(_campo('campo-quantidade'), '3');
    await tester.enterText(_campo('campo-valor'), '12000');
    await tester.pump();

    expect(_textoDo(tester, 'campo-valor'), '120,00');
    expect(tester.widget<Text>(_campo('total-calculado')).data, 'R\$ 360,00');
  });

  testWidgets('Quantidade só aceita dígitos', (WidgetTester tester) async {
    await _abrir(tester, const ExpenseFormScreen());
    await tester.enterText(_campo('campo-quantidade'), '1.5a');
    expect(_textoDo(tester, 'campo-quantidade'), '15');
  });

  testWidgets('Tipo Outros deixa a descrição obrigatória no rótulo', (WidgetTester tester) async {
    await _abrir(tester, const ExpenseFormScreen());
    expect(find.text('Descrição (opcional)'), findsOneWidget);
    await _escolherTipo(tester, 'Outros');
    expect(find.text('Descrição (obrigatória para Outros) *'), findsOneWidget);
  });

  testWidgets('Salvar: confirma com item, quantidade e total da API e volta limpo', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester, const ExpenseFormScreen());

    await tester.enterText(_campo('campo-nome'), 'Bolas');
    await _escolherTipo(tester, 'Material esportivo');
    await tester.enterText(_campo('campo-quantidade'), '3');
    await tester.enterText(_campo('campo-valor'), '12000');
    await tester.tap(find.text('GRAVAR'));
    await tester.pumpAndSettle();

    expect(repo.ultimoIdSalvo, isNull); // POST
    expect(repo.ultimoCorpo!['nome'], 'Bolas');
    expect(repo.ultimoCorpo!['tipo'], 'MATERIAL_ESPORTIVO');
    expect(repo.ultimoCorpo!['quantidade'], 3);
    expect(repo.ultimoCorpo!['valorUnitario'], 120);
    expect(repo.ultimoCorpo!['data'], isNotNull);

    expect(find.text('Despesa salva: Bolas — 3 un. — Total R\$ 360,00'), findsOneWidget);

    // Sem cache: tudo limpo de novo, só a data com hoje
    expect(find.text('Nova despesa'), findsOneWidget);
    expect(_textoDo(tester, 'campo-nome'), isEmpty);
    expect(_textoDo(tester, 'campo-quantidade'), isEmpty);
    expect(_textoDo(tester, 'campo-valor'), isEmpty);
    expect(_textoDo(tester, 'campo-descricao'), isEmpty);
    expect(find.text('Selecione o tipo'), findsOneWidget);
    expect(find.text('R\$ —'), findsOneWidget);
  });

  testWidgets('Erros da API aparecem em cada campo e somem ao corrigir', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester, const ExpenseFormScreen());
    repo.erroAoSalvar = DespesaValidacaoException(<String, String>{
      'descricao': 'A descrição é obrigatória quando o tipo for Outros.',
      'quantidade': 'Informe a quantidade.',
    }, statusCode: 400);

    await tester.enterText(_campo('campo-nome'), 'Cadeado');
    await _escolherTipo(tester, 'Outros');
    await tester.tap(find.text('GRAVAR'));
    await tester.pumpAndSettle();

    expect(find.text('A descrição é obrigatória quando o tipo for Outros.'), findsOneWidget);
    expect(find.text('Informe a quantidade.'), findsOneWidget);
    // Nada foi limpo: o usuário corrige e grava de novo
    expect(_textoDo(tester, 'campo-nome'), 'Cadeado');

    await tester.enterText(_campo('campo-quantidade'), '1');
    await tester.pump();
    expect(find.text('Informe a quantidade.'), findsNothing);
  });

  testWidgets('Pesquisa → editar → Excluir com confirmação (cancelar mantém)', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester, const ExpenseFormScreen());

    await tester.tap(find.byTooltip('Pesquisa'));
    await tester.pumpAndSettle();
    expect(find.text('Pesquisar Despesas'), findsOneWidget);
    await tester.tap(find.text('Bolas'));
    await tester.pumpAndSettle();

    // Abriu para editar
    expect(find.text('Editar despesa'), findsOneWidget);
    expect(_textoDo(tester, 'campo-nome'), 'Bolas');
    expect(_textoDo(tester, 'campo-valor'), '120,00');
    expect(tester.widget<Text>(_campo('total-calculado')).data, 'R\$ 360,00');

    // Excluir → Cancelar: nada muda
    await tester.tap(find.byTooltip('Excluir'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Cancelar'));
    await tester.pumpAndSettle();
    expect(repo.excluido, isNull);
    expect(find.text('Editar despesa'), findsOneWidget);

    // Excluir → confirmar
    await tester.tap(find.byTooltip('Excluir'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, 'Excluir'));
    await tester.pumpAndSettle();
    expect(repo.excluido, 1);
    expect(find.text('Despesa excluída: Bolas'), findsOneWidget);
    expect(find.text('Nova despesa'), findsOneWidget);
  });

  testWidgets('Editar e salvar faz PUT e confirma "Despesa alterada"', (WidgetTester tester) async {
    final _RepoFalso repo = await _abrir(tester, const ExpenseFormScreen());
    await tester.tap(find.byTooltip('Pesquisa'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Bolas'));
    await tester.pumpAndSettle();

    await tester.enterText(_campo('campo-quantidade'), '4');
    await tester.tap(find.text('GRAVAR'));
    await tester.pumpAndSettle();

    expect(repo.ultimoIdSalvo, 1);
    expect(find.text('Despesa alterada: Bolas — 4 un. — Total R\$ 480,00'), findsOneWidget);
    expect(find.text('Nova despesa'), findsOneWidget);
  });

  testWidgets('Pesquisa: mais recente primeiro, subtotal por tipo e total do filtro', (WidgetTester tester) async {
    final _Falsos f = await _abrirComRelatorios(tester, const ExpenseSearchScreen());

    // A API devolve em ordem cronológica; a tela mostra a mais recente (Água, 02/12) primeiro
    expect(tester.getTopLeft(find.text('Água')).dy, lessThan(tester.getTopLeft(find.text('Bolas')).dy));

    // Subtotal por tipo, do maior para o menor, acima da lista
    expect(find.byKey(const Key('subtotais-por-tipo')), findsOneWidget);
    expect(find.text('Material esportivo (1)'), findsOneWidget);
    expect(find.text('Bebidas e alimentação (1)'), findsOneWidget);
    expect(tester.widget<Text>(find.byKey(const ValueKey<String>('subtotal-MATERIAL_ESPORTIVO'))).data, 'R\$ 360,00');
    expect(tester.widget<Text>(find.byKey(const ValueKey<String>('subtotal-BEBIDAS_ALIMENTACAO'))).data, 'R\$ 11,00');
    expect(
      tester.getTopLeft(find.text('Material esportivo (1)')).dy,
      lessThan(tester.getTopLeft(find.text('Bebidas e alimentação (1)')).dy),
    );

    // 3 × 120,00 + 2 × 5,50 = 371,00 (somado na API)
    expect(tester.widget<Text>(_campo('total-filtro')).data, 'R\$ 371,00');
    expect(find.text('Total do filtro (2 despesas)'), findsOneWidget);

    // Abre no mês atual, todos os tipos
    final DateTime hoje = hojeEmSaoPaulo();
    expect(f.relatorios.filtrosDespesas.last.parametros, <String, dynamic>{'ano': hoje.year, 'mes': hoje.month});
  });

  testWidgets('Pesquisa: o filtro por tipo vai para a API', (WidgetTester tester) async {
    final _Falsos f = await _abrirComRelatorios(tester, const ExpenseSearchScreen());

    await tester.tap(find.byType(DropdownButtonFormField<String?>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Bebidas e alimentação').last);
    await tester.pumpAndSettle();

    expect(f.relatorios.filtrosDespesas.last.tipo, 'BEBIDAS_ALIMENTACAO');
    expect(find.text('Bolas'), findsNothing);
    expect(find.byKey(const ValueKey<String>('subtotal-MATERIAL_ESPORTIVO')), findsNothing);
    expect(tester.widget<Text>(_campo('total-filtro')).data, 'R\$ 11,00');
    expect(find.text('Total do filtro (1 despesa)'), findsOneWidget);
  });

  testWidgets('Período: Ano inteiro desliga o mês; Geral desliga mês e ano', (WidgetTester tester) async {
    final _Falsos f = await _abrirComRelatorios(tester, const ExpenseSearchScreen());
    final int ano = hojeEmSaoPaulo().year;
    bool ligado(String rotulo) =>
        tester.widget<DropdownButton<int>>(find.descendant(
          of: find.ancestor(of: find.text(rotulo), matching: find.byType(DropdownButtonFormField<int>)),
          matching: find.byType(DropdownButton<int>),
        )).onChanged != null;

    expect(find.text('Mês'), findsWidgets);
    expect(ligado('Ano'), isTrue);

    await tester.tap(find.text('Ano inteiro'));
    await tester.pumpAndSettle();
    expect(f.relatorios.filtrosDespesas.last.parametros, <String, dynamic>{'ano': ano});
    expect(f.relatorios.filtrosDespesas.last.nomeExcel, 'Despesas_$ano.xlsx');
    expect(ligado('Ano'), isTrue);
    expect(ligado(kMeses[hojeEmSaoPaulo().month - 1]), isFalse);

    await tester.tap(find.text('Geral'));
    await tester.pumpAndSettle();
    expect(f.relatorios.filtrosDespesas.last.parametros, isEmpty);
    expect(f.relatorios.filtrosDespesas.last.nomeExcel, 'Despesas_geral.xlsx');
    expect(ligado('Ano'), isFalse);
  });

  testWidgets('Exportar Excel baixa com os mesmos filtros e abre o compartilhar', (WidgetTester tester) async {
    final _Falsos f = await _abrirComRelatorios(tester, const ExpenseSearchScreen());
    final DateTime hoje = hojeEmSaoPaulo();
    final String nome = 'Despesas_${hoje.year}-${hoje.month.toString().padLeft(2, '0')}.xlsx';

    await tester.tap(find.byKey(const Key('exportar-excel')));
    await tester.pumpAndSettle();

    expect(f.relatorios.downloads, <String>['despesas $nome']);
    expect(f.exportador.compartilhados, <String>[nome]);
  });

  testWidgets('Exportar Excel: erro da API aparece num aviso', (WidgetTester tester) async {
    final _Falsos f = await _abrirComRelatorios(tester, const ExpenseSearchScreen());
    f.relatorios.erroNoDownload = ApiException('Chave de acesso inválida.', statusCode: 401);

    await tester.tap(find.byKey(const Key('exportar-excel')));
    await tester.pumpAndSettle();

    expect(find.text('Não foi possível gerar a planilha: Chave de acesso inválida.'), findsOneWidget);
    expect(f.exportador.compartilhados, isEmpty);
  });

  testWidgets('Pesquisa sem despesas: aviso e total zerado', (WidgetTester tester) async {
    final _Falsos f = await _abrirComRelatorios(tester, const ExpenseSearchScreen());
    f.repo.gravadas.clear();
    f.relatorios.filtrosDespesas.clear();
    await tester.tap(find.text('Ano inteiro'));
    await tester.pumpAndSettle();

    expect(find.text('Nenhuma despesa neste filtro.'), findsOneWidget);
    expect(tester.widget<Text>(_campo('total-filtro')).data, 'R\$ 0,00');
    expect(f.relatorios.filtrosDespesas, hasLength(1));
  });

  testWidgets('Pesquisa abre no mês atual e tem puxar para atualizar', (WidgetTester tester) async {
    await _abrir(tester, const ExpenseSearchScreen());
    expect(find.text(kMeses[hojeEmSaoPaulo().month - 1]), findsOneWidget);
    expect(find.text('${hojeEmSaoPaulo().year}'), findsOneWidget);
    expect(find.byType(RefreshIndicator), findsOneWidget);
  });
}
