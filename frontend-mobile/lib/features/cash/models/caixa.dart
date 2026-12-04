import '../../expenses/models/dinheiro.dart';
import '../../expenses/models/despesa.dart';

/// Caixa da associação como a API devolve (RF20, RF21, RF31).
/// Dinheiro sempre em CENTAVOS inteiros (RNF11), como nas despesas.
/// Todas as contas são feitas na API (somas no banco); aqui só se mostra.

const List<String> nomesDosMeses = <String>[
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
];

/// "R$ 1.234,56" ou "-R$ 50,00" (o sinal antes do símbolo, igual ao desktop e à API).
String formatarSaldo(int centavos) =>
    centavos < 0 ? '-${Dinheiro.formatar(-centavos)}' : Dinheiro.formatar(centavos);

/// GET /caixa/saldo: acumulado desde o início, em todas as temporadas.
class SaldoCaixa {
  const SaldoCaixa({required this.entradasCentavos, required this.saidasCentavos, required this.saldoCentavos});

  factory SaldoCaixa.fromJson(Map<String, dynamic> json) => SaldoCaixa(
        entradasCentavos: Dinheiro.centavosDeJson(json['totalEntradas']),
        saidasCentavos: Dinheiro.centavosDeJson(json['totalSaidas']),
        saldoCentavos: Dinheiro.centavosDeJson(json['saldo']),
      );

  final int entradasCentavos;
  final int saidasCentavos;
  final int saldoCentavos;

  /// Saldo negativo aparece em vermelho.
  bool get negativo => saldoCentavos < 0;
}

/// Uma linha do resumo anual: entradas pelo mês de referência da mensalidade, saídas pela
/// data da despesa. saldoAcumulado = desde o início até o fim do mês.
class MesCaixa {
  const MesCaixa({
    required this.mes,
    required this.nomeMes,
    required this.entradasCentavos,
    required this.saidasCentavos,
    required this.saldoMesCentavos,
    required this.saldoAcumuladoCentavos,
  });

  factory MesCaixa.fromJson(Map<String, dynamic> json) {
    final int mes = (json['mes'] as num?)?.toInt() ?? 0;
    final String? nome = json['nomeMes'] as String?;
    return MesCaixa(
      mes: mes,
      nomeMes: nome ?? (mes >= 1 && mes <= 12 ? nomesDosMeses[mes - 1] : '$mes'),
      entradasCentavos: Dinheiro.centavosDeJson(json['entradas']),
      saidasCentavos: Dinheiro.centavosDeJson(json['saidas']),
      saldoMesCentavos: Dinheiro.centavosDeJson(json['saldoMes']),
      saldoAcumuladoCentavos: Dinheiro.centavosDeJson(json['saldoAcumulado']),
    );
  }

  final int mes;
  final String nomeMes;
  final int entradasCentavos;
  final int saidasCentavos;
  final int saldoMesCentavos;
  final int saldoAcumuladoCentavos;

  bool get semMovimento => entradasCentavos == 0 && saidasCentavos == 0;
}

/// GET /caixa/resumo?ano=: os 12 meses e o total do ano.
class ResumoCaixa {
  const ResumoCaixa({
    required this.ano,
    required this.saldoAnteriorCentavos,
    required this.meses,
    required this.totalEntradasCentavos,
    required this.totalSaidasCentavos,
    required this.saldoAnoCentavos,
    required this.saldoFinalCentavos,
  });

  factory ResumoCaixa.fromJson(Map<String, dynamic> json) => ResumoCaixa(
        ano: (json['ano'] as num?)?.toInt() ?? 0,
        saldoAnteriorCentavos: Dinheiro.centavosDeJson(json['saldoAnterior']),
        meses: ((json['meses'] as List<dynamic>?) ?? const <dynamic>[])
            .whereType<Map<String, dynamic>>()
            .map(MesCaixa.fromJson)
            .toList(),
        totalEntradasCentavos: Dinheiro.centavosDeJson(json['totalEntradas']),
        totalSaidasCentavos: Dinheiro.centavosDeJson(json['totalSaidas']),
        saldoAnoCentavos: Dinheiro.centavosDeJson(json['saldoAno']),
        saldoFinalCentavos: Dinheiro.centavosDeJson(json['saldoFinal']),
      );

  final int ano;

  /// Saldo acumulado até 31/12 do ano anterior.
  final int saldoAnteriorCentavos;
  final List<MesCaixa> meses;
  final int totalEntradasCentavos;
  final int totalSaidasCentavos;
  final int saldoAnoCentavos;

  /// Saldo acumulado até 31/12 do ano.
  final int saldoFinalCentavos;
}

/// GET /caixa/prestacao-contas: o texto vem pronto da API (igual ao do desktop).
class PrestacaoContas {
  const PrestacaoContas({
    required this.ano,
    required this.mes,
    required this.referencia,
    required this.adimplentes,
    required this.inadimplentes,
    required this.dm,
    required this.texto,
  });

  factory PrestacaoContas.fromJson(Map<String, dynamic> json) => PrestacaoContas(
        ano: (json['ano'] as num?)?.toInt() ?? 0,
        mes: (json['mes'] as num?)?.toInt() ?? 0,
        referencia: (json['referencia'] as String?) ?? '',
        adimplentes: (json['adimplentes'] as num?)?.toInt() ?? 0,
        inadimplentes: (json['inadimplentes'] as num?)?.toInt() ?? 0,
        dm: (json['dm'] as num?)?.toInt() ?? 0,
        texto: (json['texto'] as String?) ?? '',
      );

  final int ano;
  final int mes;
  final String referencia;
  final int adimplentes;
  final int inadimplentes;
  final int dm;
  final String texto;
}

/// Mês de referência (ano + mês 1 a 12).
class MesReferencia {
  const MesReferencia(this.ano, this.mes);

  final int ano;
  final int mes;

  /// "Novembro/2026"
  String get rotulo => '${nomesDosMeses[mes - 1]}/$ano';

  @override
  bool operator ==(Object other) => other is MesReferencia && other.ano == ano && other.mes == mes;

  @override
  int get hashCode => Object.hash(ano, mes);

  @override
  String toString() => rotulo;
}

/// Meses já finalizados (anteriores ao mês atual em São Paulo), do mais recente
/// para o mais antigo. A prestação de contas só aceita estes (a API também confere).
List<MesReferencia> mesesFinalizados({DateTime? agora, int quantidade = 36}) {
  final DateTime hoje = hojeEmSaoPaulo(agora: agora);
  final List<MesReferencia> lista = <MesReferencia>[];
  for (int i = 1; i <= quantidade; i++) {
    // DateTime normaliza o mês 0 ou negativo para o ano anterior
    final DateTime d = DateTime(hoje.year, hoje.month - i, 1);
    lista.add(MesReferencia(d.year, d.month));
  }
  return lista;
}
