import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/core/network/api_exception.dart';
import 'package:gestorcana_mobile/features/expenses/data/despesa_repository.dart';
import 'package:gestorcana_mobile/features/expenses/models/despesa.dart';

/// Servidor falso: responde cada requisição sem rede e guarda a última.
class _ServidorFalso implements HttpClientAdapter {
  _ServidorFalso(this.responder);

  final ResponseBody Function(RequestOptions req) responder;
  RequestOptions? ultima;

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    ultima = options;
    return responder(options);
  }

  @override
  void close({bool force = false}) {}
}

ResponseBody _json(Object? corpo, int status) => ResponseBody.fromString(
      corpo == null ? '' : jsonEncode(corpo),
      status,
      headers: <String, List<String>>{
        Headers.contentTypeHeader: <String>[Headers.jsonContentType],
      },
    );

const Map<String, dynamic> _bolas = <String, dynamic>{
  'id': 10,
  'nome': 'Bolas',
  'data': '2026-12-01',
  'tipo': 'MATERIAL_ESPORTIVO',
  'tipoRotulo': 'Material esportivo',
  'quantidade': 3,
  'valorUnitario': 120.00,
  'total': 360.00,
};

(DespesaRepository, _ServidorFalso) _repo(ResponseBody Function(RequestOptions req) responder) {
  final _ServidorFalso servidor = _ServidorFalso(responder);
  final Dio dio = Dio(BaseOptions(baseUrl: 'http://api.teste'))..httpClientAdapter = servidor;
  return (DespesaRepository(dio), servidor);
}

void main() {
  test('listar envia o período e lê o total de cada item', () async {
    final (DespesaRepository repo, _ServidorFalso servidor) = _repo((_) => _json(<Object>[_bolas], 200));
    final List<Despesa> lista = await repo.listar(inicio: DateTime(2026, 12, 1), fim: DateTime(2026, 12, 31));
    expect(servidor.ultima!.path, '/despesas');
    expect(servidor.ultima!.queryParameters, <String, dynamic>{'inicio': '2026-12-01', 'fim': '2026-12-31'});
    expect(lista.single.totalCentavos, 36000);
  });

  test('listarTipos lê valor e rótulo', () async {
    final (DespesaRepository repo, _) = _repo((_) => _json(<Object>[
          <String, String>{'valor': 'OUTROS', 'rotulo': 'Outros'},
        ], 200));
    final tipos = await repo.listarTipos();
    expect(tipos.single.rotulo, 'Outros');
  });

  test('salvar sem id faz POST; com id faz PUT /despesas/{id}', () async {
    final (DespesaRepository repo, _ServidorFalso servidor) = _repo((_) => _json(_bolas, 201));
    final Map<String, dynamic> corpo = <String, dynamic>{'nome': 'Bolas', 'quantidade': 3, 'valorUnitario': 120};

    final Despesa criada = await repo.salvar(corpo: corpo);
    expect(servidor.ultima!.method, 'POST');
    expect(servidor.ultima!.path, '/despesas');
    expect(servidor.ultima!.data, corpo);
    expect(criada.resumo, 'Bolas — 3 un. — Total R\$ 360,00');

    await repo.salvar(id: 10, corpo: corpo);
    expect(servidor.ultima!.method, 'PUT');
    expect(servidor.ultima!.path, '/despesas/10');
  });

  test('400 com erros por campo → DespesaValidacaoException com o mapa', () async {
    final (DespesaRepository repo, _) = _repo((_) => _json(<String, dynamic>{
          'erros': <String, String>{
            'descricao': 'A descrição é obrigatória quando o tipo for Outros.',
            'data': 'A data da despesa não pode ser futura.',
          },
        }, 400));
    try {
      await repo.salvar(corpo: <String, dynamic>{});
      fail('deveria lançar');
    } on DespesaValidacaoException catch (e) {
      expect(e.statusCode, 400);
      expect(e.erros.keys, containsAll(<String>['descricao', 'data']));
      expect(e.message, contains('obrigatória quando o tipo for Outros'));
    }
  });

  test('GET de despesa inexistente (404) → null', () async {
    final (DespesaRepository repo, _) = _repo((_) => _json(<String, String>{'mensagem': 'Despesa não encontrada.'}, 404));
    expect(await repo.obterPorId(99), isNull);
  });

  test('DELETE de despesa inexistente (404) → mensagem da API', () async {
    final (DespesaRepository repo, _) = _repo((_) => _json(<String, String>{'mensagem': 'Despesa não encontrada.'}, 404));
    await expectLater(
      repo.excluir(99),
      throwsA(isA<ApiException>().having((ApiException e) => e.message, 'message', 'Despesa não encontrada.')),
    );
  });

  test('DELETE com sucesso (204) não lança', () async {
    final (DespesaRepository repo, _ServidorFalso servidor) = _repo((_) => _json(null, 204));
    await repo.excluir(10);
    expect(servidor.ultima!.method, 'DELETE');
    expect(servidor.ultima!.path, '/despesas/10');
  });

  test('401 (sem chave) → mensagem padrão da chave de acesso', () async {
    final (DespesaRepository repo, _) = _repo((_) => ResponseBody.fromString('Chave de acesso inválida ou ausente.', 401));
    await expectLater(
      repo.salvar(corpo: <String, dynamic>{}),
      throwsA(isA<ApiException>().having((ApiException e) => e.message, 'message', contains('chave de acesso'))),
    );
  });
}
