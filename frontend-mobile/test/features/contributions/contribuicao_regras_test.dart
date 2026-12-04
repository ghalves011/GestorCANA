import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/contributions/models/contribuicao_linha.dart';
import 'package:gestorcana_mobile/features/contributions/models/contribuicao_regras.dart';

MesContribuicao mes(SituacaoContribuicao s, {int desconto = 0, int mensalidade = 5000}) {
  final int devido = mensalidade - desconto;
  return MesContribuicao(
    mes: 1,
    situacao: s,
    mensalidadeCentavos: mensalidade,
    descontoCentavos: desconto,
    valorDevidoCentavos: devido,
    valorCentavos: s == SituacaoContribuicao.dm ? 0 : (s == SituacaoContribuicao.pago ? devido : mensalidade),
    divida: s == SituacaoContribuicao.pendente && devido > 0,
    descontoIntegral: desconto > 0 && devido == 0,
  );
}

ContribuicaoLinha linha(String nome, String? apelido, String nomeCompleto) => ContribuicaoLinha(
      jogadorId: nome.length,
      nome: nome,
      apelido: apelido,
      nomeCompleto: nomeCompleto,
      meses: List<MesContribuicao?>.filled(12, null),
    );

void main() {
  group('Opções do toque longo', () {
    test('PENDENTE sem desconto: marcar D.M e aplicar desconto', () {
      final MesContribuicao m = mes(SituacaoContribuicao.pendente);
      expect(ContribuicaoRegras.podeMarcarDm(m), isTrue);
      expect(ContribuicaoRegras.podeRemoverDm(m), isFalse);
      expect(ContribuicaoRegras.podeAplicarDesconto(m), isTrue);
      expect(ContribuicaoRegras.podeAlterarDesconto(m), isFalse);
      expect(ContribuicaoRegras.podeRemoverDesconto(m), isFalse);
      expect(ContribuicaoRegras.motivoSemOpcoes(m), isNull);
    });

    test('PENDENTE com desconto: alterar e remover desconto', () {
      final MesContribuicao m = mes(SituacaoContribuicao.pendente, desconto: 2000);
      expect(ContribuicaoRegras.podeAplicarDesconto(m), isFalse);
      expect(ContribuicaoRegras.podeAlterarDesconto(m), isTrue);
      expect(ContribuicaoRegras.podeRemoverDesconto(m), isTrue);
      expect(ContribuicaoRegras.podeMarcarDm(m), isTrue);
    });

    test('PAGO: tudo desabilitado (desconto travado), com o motivo', () {
      for (final MesContribuicao m in <MesContribuicao>[
        mes(SituacaoContribuicao.pago),
        mes(SituacaoContribuicao.pago, desconto: 2000),
        mes(SituacaoContribuicao.pago, desconto: 5000),
      ]) {
        expect(ContribuicaoRegras.podeMarcarDm(m), isFalse);
        expect(ContribuicaoRegras.podeRemoverDm(m), isFalse);
        expect(ContribuicaoRegras.podeAplicarDesconto(m), isFalse);
        expect(ContribuicaoRegras.podeAlterarDesconto(m), isFalse);
        expect(ContribuicaoRegras.podeRemoverDesconto(m), isFalse);
        expect(ContribuicaoRegras.motivoSemOpcoes(m), contains('estorne'));
      }
    });

    test('D.M: só remover D.M; desconto desabilitado', () {
      final MesContribuicao m = mes(SituacaoContribuicao.dm, desconto: 2000);
      expect(ContribuicaoRegras.podeRemoverDm(m), isTrue);
      expect(ContribuicaoRegras.podeMarcarDm(m), isFalse);
      expect(ContribuicaoRegras.podeAplicarDesconto(m), isFalse);
      expect(ContribuicaoRegras.podeAlterarDesconto(m), isFalse);
    });

    test('Mês sem cobrança: nada habilitado, pede para gerar o lote', () {
      expect(ContribuicaoRegras.podeMarcarDm(null), isFalse);
      expect(ContribuicaoRegras.podeAplicarDesconto(null), isFalse);
      expect(ContribuicaoRegras.motivoSemOpcoes(null), contains('gere o lote'));
    });
  });

  group('Validação do desconto (0 <= desconto <= mensalidade)', () {
    test('vazio, negativo e acima da mensalidade são recusados com mensagem clara', () {
      expect(ContribuicaoRegras.validarDesconto(null, 5000), 'Informe o valor do desconto.');
      expect(ContribuicaoRegras.validarDesconto(-1, 5000), 'O desconto não pode ser negativo.');
      expect(ContribuicaoRegras.validarDesconto(5001, 5000),
          'O desconto não pode ser maior que a mensalidade (R\$ 50,00).');
    });

    test('0, parcial e 100% são aceitos', () {
      expect(ContribuicaoRegras.validarDesconto(0, 5000), isNull);
      expect(ContribuicaoRegras.validarDesconto(2000, 5000), isNull);
      expect(ContribuicaoRegras.validarDesconto(5000, 5000), isNull);
    });
  });

  group('Rótulo da célula', () {
    test('D.M, Desc. 100% e valor com desconto', () {
      expect(ContribuicaoRegras.rotuloCelula(mes(SituacaoContribuicao.dm)), 'D.M');
      expect(ContribuicaoRegras.rotuloCelula(mes(SituacaoContribuicao.pago, desconto: 5000)), 'Desc. 100%');
      // Desc. 100% que voltou a pendente (estorno) continua "Desc. 100%"
      expect(ContribuicaoRegras.rotuloCelula(mes(SituacaoContribuicao.pendente, desconto: 5000)), 'Desc. 100%');
      expect(ContribuicaoRegras.rotuloCelula(mes(SituacaoContribuicao.pendente, desconto: 2000)), 'R\$ 30,00');
      expect(ContribuicaoRegras.rotuloCelula(mes(SituacaoContribuicao.pago, desconto: 2000)), 'R\$ 30,00');
      expect(ContribuicaoRegras.rotuloCelula(mes(SituacaoContribuicao.pendente)), isNull);
      expect(ContribuicaoRegras.rotuloCelula(null), isNull);
    });
  });

  group('Apelido / Nome', () {
    final ContribuicaoLinha tiradentes =
        linha('Tiradentes', 'Tiradentes', 'Joaquim José da Silva Xavier dos Santos Oliveira Júnior');
    final ContribuicaoLinha ana = linha('Ana Sem Apelido', null, 'Ana Sem Apelido');

    test('texto exibido e o outro valor', () {
      expect(ContribuicaoRegras.textoExibido(tiradentes, ExibicaoJogador.apelido), 'Tiradentes');
      expect(ContribuicaoRegras.textoExibido(tiradentes, ExibicaoJogador.nome),
          'Joaquim José da Silva Xavier dos Santos Oliveira Júnior');
      expect(ContribuicaoRegras.textoAlternativo(tiradentes, ExibicaoJogador.apelido),
          'Joaquim José da Silva Xavier dos Santos Oliveira Júnior');
      expect(ContribuicaoRegras.textoAlternativo(tiradentes, ExibicaoJogador.nome), 'Tiradentes');
      expect(ContribuicaoRegras.textoExibido(ana, ExibicaoJogador.apelido), 'Ana Sem Apelido');
      expect(ContribuicaoRegras.textoAlternativo(ana, ExibicaoJogador.nome), '(sem apelido cadastrado)');
    });

    test('ordena pelo texto exibido', () {
      final ContribuicaoLinha zeca = linha('Abel', 'Zeca', 'Abel Ferreira');
      final ContribuicaoLinha bia = linha('Bia', 'Bia', 'Zuleica Souza');
      expect(ContribuicaoRegras.ordenar(<ContribuicaoLinha>[zeca, bia], ExibicaoJogador.apelido).first, bia);
      expect(ContribuicaoRegras.ordenar(<ContribuicaoLinha>[zeca, bia], ExibicaoJogador.nome).first, zeca);
    });
  });
}
