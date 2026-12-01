import 'package:dio/dio.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/network/json_helpers.dart';
import '../models/despesa.dart';
import '../models/tipo_despesa.dart';

/// Erro 400 de /despesas com a mensagem de cada campo:
/// { "erros": { "nome": "...", "descricao": "..." } } (RNF16).
class DespesaValidacaoException extends ApiException {
  DespesaValidacaoException(this.erros, {super.statusCode}) : super(erros.values.join('\n'));

  /// Chave = campo do DTO da API (nome, descricao, data, tipo, quantidade, valorUnitario).
  final Map<String, String> erros;
}

/// Envolve o DespesaController (/despesas). POST, PUT e DELETE exigem a chave
/// de acesso; o Dio já manda o X-API-KEY quando ela está nas Configurações.
class DespesaRepository {
  DespesaRepository(this._dio);

  final Dio _dio;

  Future<List<TipoDespesa>> listarTipos() async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>('/despesas/tipos');
      final List<dynamic> data = response.data as List<dynamic>;
      return data.whereType<Map<String, dynamic>>().map(TipoDespesa.fromJson).toList();
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  /// Despesas do período [inicio, fim], da mais recente para a mais antiga,
  /// cada uma já com o total calculado pela API.
  Future<List<Despesa>> listar({required DateTime inicio, required DateTime fim}) async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>(
        '/despesas',
        queryParameters: <String, dynamic>{'inicio': toDateOnlyString(inicio), 'fim': toDateOnlyString(fim)},
      );
      final List<dynamic> data = response.data as List<dynamic>;
      return data.whereType<Map<String, dynamic>>().map(Despesa.fromJson).toList();
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  /// null se a despesa não existir mais (404).
  Future<Despesa?> obterPorId(int id) async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>('/despesas/$id');
      return Despesa.fromJson(response.data as Map<String, dynamic>);
    } on DioException catch (e) {
      if (e.response?.statusCode == 404) return null;
      throw _converter(e);
    }
  }

  /// POST (id nulo) ou PUT. Devolve a despesa como a API gravou.
  Future<Despesa> salvar({int? id, required Map<String, dynamic> corpo}) async {
    try {
      final Response<dynamic> response = id == null
          ? await _dio.post<dynamic>('/despesas', data: corpo)
          : await _dio.put<dynamic>('/despesas/$id', data: corpo);
      return Despesa.fromJson(response.data as Map<String, dynamic>);
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  /// Exclusão física (RN14). 404 vira ApiException com a mensagem da API.
  Future<void> excluir(int id) async {
    try {
      await _dio.delete<dynamic>('/despesas/$id');
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  /// Lê o corpo de erro do DespesaController. O 401 continua com a mensagem
  /// padrão da chave de acesso (ApiException.fromDioException).
  static ApiException _converter(DioException e) {
    final int? status = e.response?.statusCode;
    final dynamic data = e.response?.data;
    if (status != 401 && data is Map) {
      final dynamic erros = data['erros'];
      if (erros is Map && erros.isNotEmpty) {
        return DespesaValidacaoException(
          erros.map((dynamic k, dynamic v) => MapEntry<String, String>(k.toString(), v.toString())),
          statusCode: status,
        );
      }
      final dynamic mensagem = data['mensagem'];
      if (mensagem != null && mensagem.toString().trim().isNotEmpty) {
        return ApiException(mensagem.toString().trim(), statusCode: status);
      }
    }
    return ApiException.fromDioException(e);
  }
}
