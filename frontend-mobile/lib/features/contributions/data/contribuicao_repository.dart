import 'package:dio/dio.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/network/json_helpers.dart';
import '../../expenses/models/dinheiro.dart';
import '../models/contribuicao_linha.dart';

/// Wraps ContribuicaoController (/contribuicoes).
class ContribuicaoRepository {
  ContribuicaoRepository(this._dio);

  final Dio _dio;

  /// These endpoints return plain text (not JSON) — e.g. "OK" or a
  /// human-readable message — so Dio's default JSON auto-decode must be
  /// disabled or it throws a FormatException on the raw body.
  Options get _plainText => Options(responseType: ResponseType.plain);

  /// Matriz detalhada: situação (PENDENTE, PAGO, DM), desconto e valores de cada mês,
  /// com apelido e nome completo. A busca encontra pelos dois. Goleiros e avulsos (isentos) não vêm.
  Future<List<ContribuicaoLinha>> listarMatriz({required int ano, String busca = ''}) async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>(
        '/contribuicoes/detalhada',
        queryParameters: <String, dynamic>{'ano': ano, 'busca': busca},
      );
      final List<dynamic> data = response.data as List<dynamic>;
      return data.map(ContribuicaoLinha.fromJson).toList();
    } on DioException catch (e) {
      throw ApiException.fromDioException(e);
    }
  }

  // --- D.M e desconto (RF28, RN20, RN21). Exigem a chave X-API-KEY. ---

  /// Só em mês PENDENTE (409 nos demais; 404 se o lote não foi gerado).
  Future<void> marcarDm({required int jogadorId, required int mes, required int ano}) =>
      _enviar(() => _dio.put<dynamic>('/contribuicoes/dm',
          data: <String, dynamic>{'jogadorId': jogadorId, 'mes': mes, 'ano': ano}));

  /// Volta o mês para PENDENTE; o desconto guardado volta a valer.
  Future<void> removerDm({required int jogadorId, required int mes, required int ano}) =>
      _enviar(() => _dio.delete<dynamic>('/contribuicoes/dm',
          queryParameters: <String, dynamic>{'jogadorId': jogadorId, 'mes': mes, 'ano': ano}));

  /// Aplica ou altera o desconto (0 <= desconto <= mensalidade). 100% quita o mês.
  Future<void> aplicarDesconto({
    required int jogadorId,
    required int mes,
    required int ano,
    required int descontoCentavos,
  }) =>
      _enviar(() => _dio.put<dynamic>('/contribuicoes/desconto', data: <String, dynamic>{
            'jogadorId': jogadorId,
            'mes': mes,
            'ano': ano,
            'desconto': Dinheiro.paraJson(descontoCentavos),
          }));

  Future<void> removerDesconto({required int jogadorId, required int mes, required int ano}) =>
      _enviar(() => _dio.delete<dynamic>('/contribuicoes/desconto',
          queryParameters: <String, dynamic>{'jogadorId': jogadorId, 'mes': mes, 'ano': ano}));

  /// As respostas de erro (400/404/409) vêm em texto simples: o ApiException mostra a mensagem da API.
  Future<void> _enviar(Future<Response<dynamic>> Function() chamada) async {
    try {
      await chamada();
    } on DioException catch (e) {
      throw ApiException.fromDioException(e);
    }
  }

  /// Registers a payment. Returns the backend's plain-text result ("OK").
  Future<String> registrarPagamento({
    required int jogadorId,
    required int mes,
    required int ano,
    double valor = 50.0,
  }) async {
    try {
      final Response<dynamic> response = await _dio.post<dynamic>(
        '/contribuicoes',
        data: <String, dynamic>{'jogadorId': jogadorId, 'mes': mes, 'ano': ano, 'valor': valor},
        options: _plainText,
      );
      return unwrapQuotedString(response.data);
    } on DioException catch (e) {
      throw ApiException.fromDioException(e);
    }
  }

  /// Bulk-generates 12 pending monthly charges for every player for [ano],
  /// skipping months that already have a record.
  Future<String> gerarLote({required int ano, double valor = 50.0}) async {
    try {
      final Response<dynamic> response = await _dio.post<dynamic>(
        '/contribuicoes/gerar-lote',
        data: <String, dynamic>{'ano': ano, 'valor': valor},
        options: _plainText,
      );
      return unwrapQuotedString(response.data);
    } on DioException catch (e) {
      throw ApiException.fromDioException(e);
    }
  }

  /// WhatsApp-formatted receipt text.
  Future<String> obterRecibo({required int jogadorId, required int mes, required int ano}) async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>(
        '/contribuicoes/recibo',
        queryParameters: <String, dynamic>{'jogadorId': jogadorId, 'mes': mes, 'ano': ano},
        options: _plainText,
      );
      return unwrapQuotedString(response.data);
    } on DioException catch (e) {
      throw ApiException.fromDioException(e);
    }
  }

  /// Estorno: o mês volta para PENDENTE (o desconto é mantido; nada é apagado).
  Future<void> estornarPagamento({required int jogadorId, required int mes, required int ano}) async {
    try {
      await _dio.delete<dynamic>(
        '/contribuicoes',
        queryParameters: <String, dynamic>{'jogadorId': jogadorId, 'mes': mes, 'ano': ano},
        options: _plainText,
      );
    } on DioException catch (e) {
      throw ApiException.fromDioException(e);
    }
  }

  /// Business rule: player can't play if suspended OR has any unpaid month
  /// between admission month (or Jan if admitted a previous year) and the
  /// current month of the current year.
  Future<bool> podeJogar(int jogadorId) async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>('/contribuicoes/pode-jogar/$jogadorId');
      return parseFlexibleBool(response.data);
    } on DioException catch (e) {
      throw ApiException.fromDioException(e);
    }
  }
}
