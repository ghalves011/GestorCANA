import '../../../core/network/json_helpers.dart';
import '../../expenses/models/despesa.dart';
import '../../expenses/models/dinheiro.dart';

/// Relatórios financeiros como a API devolve (/relatorios/**). Dinheiro em CENTAVOS
/// inteiros (RNF11). Todas as somas são feitas na API (no banco); aqui só se mostra.

/// Período do relatório de despesas (RN09: mês/ano civil da data da despesa).
enum PeriodoRelatorio {
  mes('Mês'),
  ano('Ano inteiro'),
  geral('Geral (tudo)');

  const PeriodoRelatorio(this.rotulo);

  final String rotulo;
}

/// Filtros do relatório de despesas, iguais aos da tela e do Excel.
class FiltroRelatorioDespesas {
  const FiltroRelatorioDespesas({required this.periodo, required this.ano, required this.mes, this.tipo});

  final PeriodoRelatorio periodo;
  final int ano;
  final int mes;

  /// null = todos os tipos.
  final String? tipo;

  /// Parâmetros da API: ano e mes = o mês; só o ano = o ano inteiro; nenhum = geral.
  Map<String, dynamic> get parametros => <String, dynamic>{
        if (periodo != PeriodoRelatorio.geral) 'ano': ano,
        if (periodo == PeriodoRelatorio.mes) 'mes': mes,
        if (tipo != null) 'tipo': tipo,
      };

  /// O nome que a API dá ao arquivo (usado se o cabeçalho não vier).
  String get nomeExcel => switch (periodo) {
        PeriodoRelatorio.mes => 'Despesas_$ano-${mes.toString().padLeft(2, '0')}.xlsx',
        PeriodoRelatorio.ano => 'Despesas_$ano.xlsx',
        PeriodoRelatorio.geral => 'Despesas_geral.xlsx',
      };

  @override
  bool operator ==(Object other) =>
      other is FiltroRelatorioDespesas &&
      other.periodo == periodo &&
      other.ano == ano &&
      other.mes == mes &&
      other.tipo == tipo;

  @override
  int get hashCode => Object.hash(periodo, ano, mes, tipo);

  @override
  String toString() => 'FiltroRelatorioDespesas(${periodo.name}, $parametros)';
}

/// Subtotal de um tipo no período (RF18): "Manutenção do campo: R$ 1.060,00".
class SubtotalTipoDespesa {
  const SubtotalTipoDespesa({
    required this.tipo,
    required this.tipoRotulo,
    required this.quantidade,
    required this.totalCentavos,
  });

  factory SubtotalTipoDespesa.fromJson(Map<String, dynamic> json) => SubtotalTipoDespesa(
        tipo: (json['tipo'] ?? '').toString(),
        tipoRotulo: (json['tipoRotulo'] ?? json['tipo'] ?? '').toString(),
        quantidade: parseFlexibleInt(json['quantidade']),
        totalCentavos: Dinheiro.centavosDeJson(json['total']),
      );

  final String tipo;
  final String tipoRotulo;
  final int quantidade;
  final int totalCentavos;
}

/// GET /relatorios/despesas (RF17-RF19).
class RelatorioDespesas {
  const RelatorioDespesas({
    required this.descricao,
    this.tipoRotulo,
    required this.despesas,
    required this.subtotais,
    required this.quantidade,
    required this.totalCentavos,
  });

  factory RelatorioDespesas.fromJson(Map<String, dynamic> json) => RelatorioDespesas(
        descricao: (json['descricao'] ?? '').toString(),
        tipoRotulo: json['tipoRotulo']?.toString(),
        despesas: (json['despesas'] as List<dynamic>? ?? const <dynamic>[])
            .whereType<Map<String, dynamic>>()
            .map(Despesa.fromJson)
            .toList(),
        subtotais: (json['subtotais'] as List<dynamic>? ?? const <dynamic>[])
            .whereType<Map<String, dynamic>>()
            .map(SubtotalTipoDespesa.fromJson)
            .toList(),
        quantidade: parseFlexibleInt(json['quantidade']),
        totalCentavos: Dinheiro.centavosDeJson(json['total']),
      );

  /// "Novembro/2026", "2026" ou "Geral".
  final String descricao;
  final String? tipoRotulo;

  /// Em ordem cronológica, como a API e o Excel (a mais antiga primeiro).
  final List<Despesa> despesas;
  final List<SubtotalTipoDespesa> subtotais;
  final int quantidade;
  final int totalCentavos;

  /// Para a tela: da mais recente para a mais antiga.
  List<Despesa> get maisRecentesPrimeiro => despesas.reversed.toList();
}

/// Um jogador com mensalidades vencidas e não pagas.
class Inadimplente {
  const Inadimplente({
    required this.jogadorId,
    this.apelido,
    required this.nome,
    this.telefone,
    required this.mesesAbreviados,
    required this.quantidadeMeses,
    required this.totalDevidoCentavos,
  });

  factory Inadimplente.fromJson(Map<String, dynamic> json) {
    final String? telefone = json['telefone']?.toString().trim();
    return Inadimplente(
      jogadorId: parseFlexibleInt(json['jogadorId']),
      apelido: json['apelido']?.toString(),
      nome: (json['nome'] ?? '').toString(),
      telefone: (telefone == null || telefone.isEmpty) ? null : telefone,
      mesesAbreviados: (json['mesesAbreviados'] ?? '').toString(),
      quantidadeMeses: parseFlexibleInt(json['quantidadeMeses']),
      totalDevidoCentavos: Dinheiro.centavosDeJson(json['totalDevido']),
    );
  }

  final int jogadorId;
  final String? apelido;
  final String nome;

  /// "(19) 99999-9999", já formatado pela API; null se o cadastro não tiver.
  final String? telefone;

  /// "Out, Nov".
  final String mesesAbreviados;
  final int quantidadeMeses;
  final int totalDevidoCentavos;

  /// Apelido; sem apelido, o nome.
  String get apelidoOuNome => (apelido == null || apelido!.trim().isEmpty) ? nome : apelido!;
}

/// GET /relatorios/inadimplentes: do maior para o menor total devido.
class RelatorioInadimplentes {
  const RelatorioInadimplentes({
    required this.ano,
    required this.ateMes,
    required this.referencia,
    required this.inadimplentes,
    required this.quantidade,
    required this.totalDevidoCentavos,
  });

  factory RelatorioInadimplentes.fromJson(Map<String, dynamic> json) => RelatorioInadimplentes(
        ano: parseFlexibleInt(json['ano']),
        ateMes: parseFlexibleInt(json['ateMes']),
        referencia: (json['referencia'] ?? '').toString(),
        inadimplentes: (json['inadimplentes'] as List<dynamic>? ?? const <dynamic>[])
            .whereType<Map<String, dynamic>>()
            .map(Inadimplente.fromJson)
            .toList(),
        quantidade: parseFlexibleInt(json['quantidadeInadimplentes']),
        totalDevidoCentavos: Dinheiro.centavosDeJson(json['totalDevido']),
      );

  final int ano;
  final int ateMes;

  /// "Novembro/2026".
  final String referencia;
  final List<Inadimplente> inadimplentes;
  final int quantidade;
  final int totalDevidoCentavos;
}

/// Filtros do relatório de inadimplentes.
class FiltroInadimplentes {
  const FiltroInadimplentes({required this.ano, required this.ateMes});

  final int ano;
  final int ateMes;

  String get nomeExcel => 'Inadimplentes_ate_$ano-${ateMes.toString().padLeft(2, '0')}.xlsx';

  @override
  bool operator ==(Object other) => other is FiltroInadimplentes && other.ano == ano && other.ateMes == ateMes;

  @override
  int get hashCode => Object.hash(ano, ateMes);

  @override
  String toString() => 'FiltroInadimplentes($ano, até $ateMes)';
}

/// A mensalidade vence no dia 10 (RN18).
const int kDiaVencimento = 10;

/// Último mês já vencido, no fuso de São Paulo (mesma regra da API):
/// no dia 08/12 é novembro; no dia 11/12, já é dezembro; de 1º a 10/01, dezembro do ano anterior.
/// Devolve (ano, mês).
({int ano, int mes}) ultimoMesVencido({DateTime? agora}) {
  final DateTime hoje = hojeEmSaoPaulo(agora: agora);
  if (hoje.day > kDiaVencimento) {
    return (ano: hoje.year, mes: hoje.month);
  }
  return hoje.month == 1 ? (ano: hoje.year - 1, mes: 12) : (ano: hoje.year, mes: hoje.month - 1);
}
