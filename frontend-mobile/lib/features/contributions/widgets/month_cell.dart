import 'package:flutter/material.dart';

import '../models/contribuicao_linha.dart';
import '../models/contribuicao_regras.dart';

const List<String> kMesesAbrev = <String>[
  'Jan', 'Fev', 'Mar', 'Abr', 'Mai', 'Jun', 'Jul', 'Ago', 'Set', 'Out', 'Nov', 'Dez',
];

// Mesmas cores do desktop (ContribuicaoView)
const Color kCorDm = Color(0xFF5E35B1);
const Color kCorDmFundo = Color(0xFFEDE7F6);
const Color kCorDescIntegral = Color(0xFF1B5E20);
const Color kCorDescIntegralFundo = Color(0xFFE8F5E9);
const Color kCorDescPendente = Color(0xFFB35C00);
const Color kCorDescPago = Color(0xFF2E7D32);

/// Um mês da matriz de contribuições.
/// - pendente / pago sem desconto: ícone vazio / ✓ verde;
/// - D.M: "D.M" em roxo;
/// - desconto de 100%: "Desc. 100%" em verde;
/// - desconto parcial: o valor devido (laranja se pendente, verde com ✓ se pago).
/// Toque: pagar / recibo / estorno. Toque longo: D.M e desconto.
class MonthCell extends StatelessWidget {
  const MonthCell({
    super.key,
    required this.mesIndex0,
    required this.mes,
    required this.onTap,
    this.onLongPress,
  });

  static const double largura = 60;

  final int mesIndex0;
  final MesContribuicao? mes;
  final VoidCallback onTap;
  final VoidCallback? onLongPress;

  @override
  Widget build(BuildContext context) {
    final MesContribuicao? m = mes;
    final String? rotulo = ContribuicaoRegras.rotuloCelula(m);
    final bool pago = m != null && m.pago;

    Color fundo = pago ? Colors.green.withValues(alpha: 0.15) : Colors.grey.withValues(alpha: 0.12);
    Color borda = pago ? Colors.green : Colors.grey.shade400;
    Color corTexto = kCorDescPendente;
    if (m != null && m.emDm) {
      fundo = kCorDmFundo;
      borda = kCorDm;
      corTexto = kCorDm;
    } else if (m != null && m.descontoIntegral) {
      fundo = kCorDescIntegralFundo;
      borda = kCorDescIntegral;
      corTexto = kCorDescIntegral;
    } else if (m != null && m.temDesconto) {
      borda = pago ? kCorDescPago : kCorDescPendente;
      corTexto = pago ? kCorDescPago : kCorDescPendente;
    }

    final Widget inferior;
    if (rotulo == null) {
      inferior = Icon(
        pago ? Icons.check_circle : Icons.radio_button_unchecked,
        size: 16,
        color: pago ? Colors.green : Colors.grey,
      );
    } else {
      final bool pagoComDesconto = m != null && m.pago && m.temDesconto && !m.descontoIntegral;
      inferior = SizedBox(
        height: 16,
        // Encolhe o texto se precisar: a célula nunca muda de largura
        child: FittedBox(
          fit: BoxFit.scaleDown,
          child: Text(
            pagoComDesconto ? '✓ $rotulo' : rotulo,
            maxLines: 1,
            style: TextStyle(fontSize: 10, fontWeight: FontWeight.bold, color: corTexto),
          ),
        ),
      );
    }

    return Semantics(
      label: '${kMesesAbrev[mesIndex0]}: ${ContribuicaoRegras.descricao(m)}',
      child: InkWell(
        onTap: onTap,
        onLongPress: onLongPress,
        borderRadius: BorderRadius.circular(8),
        child: Container(
          width: largura,
          padding: const EdgeInsets.symmetric(vertical: 6, horizontal: 2),
          decoration: BoxDecoration(
            color: fundo,
            borderRadius: BorderRadius.circular(8),
            border: Border.all(color: borda),
          ),
          child: Column(
            children: <Widget>[
              Text(kMesesAbrev[mesIndex0], style: const TextStyle(fontSize: 11)),
              inferior,
            ],
          ),
        ),
      ),
    );
  }
}
