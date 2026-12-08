import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/reports/models/relatorios.dart';

void main() {
  group('Último mês vencido (vence no dia 10, horário de São Paulo)', () {
    test('Dia 08/12: novembro', () {
      expect(ultimoMesVencido(agora: DateTime.utc(2026, 12, 8, 15)), (ano: 2026, mes: 11));
    });

    test('Dia 10/12 ainda é novembro; dia 11/12 já é dezembro', () {
      expect(ultimoMesVencido(agora: DateTime.utc(2026, 12, 10, 23)), (ano: 2026, mes: 11));
      expect(ultimoMesVencido(agora: DateTime.utc(2026, 12, 11, 15)), (ano: 2026, mes: 12));
    });

    test('Fuso: 11/12 às 01h UTC ainda é dia 10 em São Paulo', () {
      expect(ultimoMesVencido(agora: DateTime.utc(2026, 12, 11, 1)), (ano: 2026, mes: 11));
    });

    test('De 1º a 10 de janeiro: dezembro do ano anterior', () {
      expect(ultimoMesVencido(agora: DateTime.utc(2027, 1, 5, 15)), (ano: 2026, mes: 12));
      expect(ultimoMesVencido(agora: DateTime.utc(2027, 1, 11, 15)), (ano: 2027, mes: 1));
    });
  });

  group('Filtro do relatório de despesas', () {
    test('Mês: ano e mês; nome do arquivo com AAAA-MM', () {
      const FiltroRelatorioDespesas f = FiltroRelatorioDespesas(periodo: PeriodoRelatorio.mes, ano: 2026, mes: 3);
      expect(f.parametros, <String, dynamic>{'ano': 2026, 'mes': 3});
      expect(f.nomeExcel, 'Despesas_2026-03.xlsx');
    });

    test('Ano inteiro: só o ano', () {
      const FiltroRelatorioDespesas f =
          FiltroRelatorioDespesas(periodo: PeriodoRelatorio.ano, ano: 2026, mes: 3, tipo: 'OUTROS');
      expect(f.parametros, <String, dynamic>{'ano': 2026, 'tipo': 'OUTROS'});
      expect(f.nomeExcel, 'Despesas_2026.xlsx');
    });

    test('Geral: sem ano nem mês', () {
      const FiltroRelatorioDespesas f = FiltroRelatorioDespesas(periodo: PeriodoRelatorio.geral, ano: 2026, mes: 3);
      expect(f.parametros, isEmpty);
      expect(f.nomeExcel, 'Despesas_geral.xlsx');
    });

    test('Filtros iguais são o mesmo (cache do provider)', () {
      expect(
        const FiltroRelatorioDespesas(periodo: PeriodoRelatorio.mes, ano: 2026, mes: 3),
        const FiltroRelatorioDespesas(periodo: PeriodoRelatorio.mes, ano: 2026, mes: 3),
      );
      expect(
        const FiltroRelatorioDespesas(periodo: PeriodoRelatorio.mes, ano: 2026, mes: 3),
        isNot(const FiltroRelatorioDespesas(periodo: PeriodoRelatorio.mes, ano: 2026, mes: 3, tipo: 'OUTROS')),
      );
    });
  });

  test('Nome do Excel de inadimplentes', () {
    expect(const FiltroInadimplentes(ano: 2026, ateMes: 9).nomeExcel, 'Inadimplentes_ate_2026-09.xlsx');
  });

  test('Relatório de despesas: lê o JSON da API; a tela recebe a mais recente primeiro', () {
    final RelatorioDespesas r = RelatorioDespesas.fromJson(<String, dynamic>{
      'periodo': 'MES',
      'descricao': 'Dezembro/2026',
      'despesas': <Map<String, dynamic>>[
        <String, dynamic>{
          'id': 1, 'nome': 'Cal', 'data': '2026-12-01', 'tipo': 'MANUTENCAO_CAMPO', //
          'tipoRotulo': 'Manutenção do campo', 'quantidade': 2, 'valorUnitario': 530.00, 'total': 1060.00,
        },
        <String, dynamic>{
          'id': 2, 'nome': 'Água', 'data': '2026-12-05', 'tipo': 'BEBIDAS_ALIMENTACAO', //
          'tipoRotulo': 'Bebidas e alimentação', 'quantidade': 2, 'valorUnitario': 5.50, 'total': 11.00,
        },
      ],
      'subtotais': <Map<String, dynamic>>[
        <String, dynamic>{
          'tipo': 'MANUTENCAO_CAMPO', 'tipoRotulo': 'Manutenção do campo', 'quantidade': 1, 'total': 1060.00, //
        },
        <String, dynamic>{
          'tipo': 'BEBIDAS_ALIMENTACAO', 'tipoRotulo': 'Bebidas e alimentação', 'quantidade': 1, 'total': 11.00, //
        },
      ],
      'quantidade': 2,
      'total': 1071.00,
    });

    expect(r.descricao, 'Dezembro/2026');
    expect(r.despesas.map((d) => d.nome), <String>['Cal', 'Água']);
    expect(r.maisRecentesPrimeiro.map((d) => d.nome), <String>['Água', 'Cal']);
    expect(r.subtotais.first.tipoRotulo, 'Manutenção do campo');
    expect(r.subtotais.first.totalCentavos, 106000);
    expect(r.quantidade, 2);
    expect(r.totalCentavos, 107100);
  });

  test('Relatório de inadimplentes: telefone em branco vira null; sem apelido usa o nome', () {
    final RelatorioInadimplentes r = RelatorioInadimplentes.fromJson(<String, dynamic>{
      'ano': 2026,
      'ateMes': 11,
      'referencia': 'Novembro/2026',
      'inadimplentes': <Map<String, dynamic>>[
        <String, dynamic>{
          'jogadorId': 7, 'apelido': 'Tiradentes', 'nome': 'Joaquim', 'telefone': '(19) 99999-8888', //
          'mesesAbreviados': 'Out, Nov', 'quantidadeMeses': 2, 'totalDevido': 100.00,
        },
        <String, dynamic>{
          'jogadorId': 9, 'apelido': '  ', 'nome': 'Beatriz Souza', 'telefone': '  ', //
          'mesesAbreviados': 'Nov', 'quantidadeMeses': 1, 'totalDevido': 50.00,
        },
      ],
      'quantidadeInadimplentes': 2,
      'totalDevido': 150.00,
    });

    expect(r.referencia, 'Novembro/2026');
    expect(r.inadimplentes.first.telefone, '(19) 99999-8888');
    expect(r.inadimplentes.first.totalDevidoCentavos, 10000);
    expect(r.inadimplentes.last.telefone, isNull);
    expect(r.inadimplentes.last.apelidoOuNome, 'Beatriz Souza');
    expect(r.quantidade, 2);
    expect(r.totalDevidoCentavos, 15000);
  });
}
