import 'package:dio/dio.dart';

import '../../../core/network/api_exception.dart';
import '../models/caixa.dart';

/// Envolve o CaixaController (/caixa). TODAS as rotas, inclusive as consultas,
/// exigem a chave de acesso (o saldo é informação da diretoria); o Dio já manda
/// o X-API-KEY quando ela está nas Configurações (ou no modo de teste).
class CaixaRepository {
  CaixaRepository(this._dio);

  final Dio _dio;

  Future<SaldoCaixa> saldo() async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>('/caixa/saldo');
      return SaldoCaixa.fromJson(response.data as Map<String, dynamic>);
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  Future<ResumoCaixa> resumo(int ano) async {
    try {
      final Response<dynamic> response =
          await _dio.get<dynamic>('/caixa/resumo', queryParameters: <String, dynamic>{'ano': ano});
      return ResumoCaixa.fromJson(response.data as Map<String, dynamic>);
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  /// Só meses já finalizados; a API responde 400 com a mensagem para os outros.
  Future<PrestacaoContas> prestacaoContas({required int ano, required int mes}) async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>(
        '/caixa/prestacao-contas',
        queryParameters: <String, dynamic>{'ano': ano, 'mes': mes},
      );
      return PrestacaoContas.fromJson(response.data as Map<String, dynamic>);
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  /// 400 vem como { "erros": { "campo": "mensagem" } }: junta as mensagens.
  /// O 401 continua com a mensagem padrão da chave de acesso.
  static ApiException _converter(DioException e) {
    final int? status = e.response?.statusCode;
    final dynamic data = e.response?.data;
    if (status != 401 && data is Map) {
      final dynamic erros = data['erros'];
      if (erros is Map && erros.isNotEmpty) {
        return ApiException(erros.values.map((dynamic v) => v.toString()).join('\n'), statusCode: status);
      }
    }
    return ApiException.fromDioException(e);
  }
}
