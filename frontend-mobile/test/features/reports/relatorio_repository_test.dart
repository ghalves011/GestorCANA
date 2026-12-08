import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/core/network/api_exception.dart';
import 'package:gestorcana_mobile/features/reports/data/relatorio_repository.dart';
import 'package:gestorcana_mobile/features/reports/models/relatorios.dart';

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

ResponseBody _json(Object corpo, int status) => ResponseBody.fromString(
      jsonEncode(corpo),
      status,
      headers: <String, List<String>>{
        Headers.contentTypeHeader: <String>[Headers.jsonContentType],
      },
    );

ResponseBody _planilha(List<int> bytes, {String? nome}) => ResponseBody.fromBytes(
      bytes,
      200,
      headers: <String, List<String>>{
        Headers.contentTypeHeader: <String>['application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'],
        if (nome != null) 'content-disposition': <String>['attachment; filename="$nome"'],
      },
    );

(RelatorioRepository, _ServidorFalso) _repo(ResponseBody Function(RequestOptions req) responder) {
  final _ServidorFalso servidor = _ServidorFalso(responder);
  final Dio dio = Dio(BaseOptions(baseUrl: 'http://api.teste'))..httpClientAdapter = servidor;
  return (RelatorioRepository(dio), servidor);
}

const FiltroRelatorioDespesas _dezembro = FiltroRelatorioDespesas(periodo: PeriodoRelatorio.mes, ano: 2026, mes: 12);

void main() {
  test('Despesas: manda o período e o tipo e lê o total', () async {
    final (RelatorioRepository repo, _ServidorFalso servidor) = _repo(
      (_) => _json(<String, dynamic>{
        'descricao': '2026',
        'despesas': <dynamic>[],
        'subtotais': <dynamic>[],
        'quantidade': 0,
        'total': 0,
      }, 200),
    );
    final RelatorioDespesas r = await repo.despesas(
      const FiltroRelatorioDespesas(periodo: PeriodoRelatorio.ano, ano: 2026, mes: 12, tipo: 'OUTROS'),
    );
    expect(servidor.ultima!.path, '/relatorios/despesas');
    expect(servidor.ultima!.queryParameters, <String, dynamic>{'ano': 2026, 'tipo': 'OUTROS'});
    expect(r.descricao, '2026');
    expect(r.totalCentavos, 0);
  });

  test('Inadimplentes: manda o ano e o "até o mês"', () async {
    final (RelatorioRepository repo, _ServidorFalso servidor) = _repo(
      (_) => _json(<String, dynamic>{
        'ano': 2026,
        'ateMes': 11,
        'referencia': 'Novembro/2026',
        'inadimplentes': <dynamic>[],
        'quantidadeInadimplentes': 0,
        'totalDevido': 0,
      }, 200),
    );
    final RelatorioInadimplentes r = await repo.inadimplentes(const FiltroInadimplentes(ano: 2026, ateMes: 11));
    expect(servidor.ultima!.path, '/relatorios/inadimplentes');
    expect(servidor.ultima!.queryParameters, <String, dynamic>{'ano': 2026, 'ateMes': 11});
    expect(r.referencia, 'Novembro/2026');
  });

  test('Mês não vencido (400): a mensagem da API aparece', () async {
    final (RelatorioRepository repo, _) = _repo(
      (_) => _json(<String, dynamic>{
        'erros': <String, String>{'ateMes': 'A mensalidade de Dezembro/2026 ainda não venceu (vence no dia 10).'},
      }, 400),
    );
    await expectLater(
      repo.inadimplentes(const FiltroInadimplentes(ano: 2026, ateMes: 12)),
      throwsA(isA<ApiException>()
          .having((ApiException e) => e.message, 'message', 'A mensalidade de Dezembro/2026 ainda não venceu (vence no dia 10).')
          .having((ApiException e) => e.statusCode, 'statusCode', 400)),
    );
  });

  test('Excel: bytes e o nome do Content-Disposition', () async {
    final (RelatorioRepository repo, _ServidorFalso servidor) =
        _repo((_) => _planilha(<int>[0x50, 0x4B, 3, 4], nome: 'Despesas_2026-12.xlsx'));
    final ArquivoBaixado arquivo = await repo.excelDespesas(_dezembro);
    expect(servidor.ultima!.path, '/relatorios/despesas/excel');
    expect(servidor.ultima!.queryParameters, <String, dynamic>{'ano': 2026, 'mes': 12});
    expect(servidor.ultima!.responseType, ResponseType.bytes);
    expect(arquivo.bytes, <int>[0x50, 0x4B, 3, 4]);
    expect(arquivo.nome, 'Despesas_2026-12.xlsx');
  });

  test('Excel sem Content-Disposition: usa o nome padrão do filtro', () async {
    final (RelatorioRepository repo, _ServidorFalso servidor) = _repo((_) => _planilha(<int>[1, 2, 3]));

    expect((await repo.excelInadimplentes(const FiltroInadimplentes(ano: 2026, ateMes: 11))).nome,
        'Inadimplentes_ate_2026-11.xlsx');
    expect(servidor.ultima!.path, '/relatorios/inadimplentes/excel');

    expect((await repo.excelCaixa(2026)).nome, 'Caixa_2026.xlsx');
    expect(servidor.ultima!.path, '/caixa/resumo/excel');
    expect(servidor.ultima!.queryParameters, <String, dynamic>{'ano': 2026});
  });

  test('Erro no download: o corpo chega em bytes e a mensagem da API é lida', () async {
    final (RelatorioRepository repo, _) = _repo(
      (_) => _json(<String, dynamic>{
        'erros': <String, String>{'ano': 'Informe o ano junto com o mês.'},
      }, 400),
    );
    await expectLater(
      repo.excelDespesas(_dezembro),
      throwsA(isA<ApiException>().having((ApiException e) => e.message, 'message', 'Informe o ano junto com o mês.')),
    );
  });

  test('Sem a chave (401) no download: continua 401', () async {
    final (RelatorioRepository repo, _) = _repo((_) => _json(<String, dynamic>{'erro': 'Chave inválida'}, 401));
    await expectLater(
      repo.excelCaixa(2026),
      throwsA(isA<ApiException>().having((ApiException e) => e.statusCode, 'statusCode', 401)),
    );
  });

  test('nomeDoArquivo lê o filename do cabeçalho', () {
    expect(RelatorioRepository.nomeDoArquivo('attachment; filename="Caixa_2026.xlsx"'), 'Caixa_2026.xlsx');
    expect(RelatorioRepository.nomeDoArquivo('attachment'), isNull);
    expect(RelatorioRepository.nomeDoArquivo(null), isNull);
  });
}
