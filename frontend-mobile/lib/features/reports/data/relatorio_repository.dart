import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';

import '../../../core/network/api_exception.dart';
import '../models/relatorios.dart';

/// Um arquivo baixado da API (.xlsx): os bytes e o nome sugerido no Content-Disposition.
class ArquivoBaixado {
  const ArquivoBaixado({required this.bytes, required this.nome});

  final Uint8List bytes;
  final String nome;
}

/// Envolve o RelatorioController (/relatorios) e a exportação do caixa (/caixa/resumo/excel).
/// TODAS as rotas, inclusive as consultas, exigem a chave de acesso (dados financeiros e
/// pessoais); o Dio já manda o X-API-KEY quando ela está nas Configurações (ou no modo de teste).
class RelatorioRepository {
  RelatorioRepository(this._dio);

  final Dio _dio;

  /// Relatório de despesas: lista (ordem cronológica), subtotal por tipo e total.
  Future<RelatorioDespesas> despesas(FiltroRelatorioDespesas filtro) async {
    try {
      final Response<dynamic> response =
          await _dio.get<dynamic>('/relatorios/despesas', queryParameters: filtro.parametros);
      return RelatorioDespesas.fromJson(response.data as Map<String, dynamic>);
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  /// Inadimplentes do ano até "ateMes" (um mês já vencido; a API recusa os outros com 400).
  Future<RelatorioInadimplentes> inadimplentes(FiltroInadimplentes filtro) async {
    try {
      final Response<dynamic> response = await _dio.get<dynamic>(
        '/relatorios/inadimplentes',
        queryParameters: <String, dynamic>{'ano': filtro.ano, 'ateMes': filtro.ateMes},
      );
      return RelatorioInadimplentes.fromJson(response.data as Map<String, dynamic>);
    } on DioException catch (e) {
      throw _converter(e);
    }
  }

  Future<ArquivoBaixado> excelDespesas(FiltroRelatorioDespesas filtro) =>
      _baixar('/relatorios/despesas/excel', filtro.parametros, filtro.nomeExcel);

  Future<ArquivoBaixado> excelInadimplentes(FiltroInadimplentes filtro) => _baixar(
        '/relatorios/inadimplentes/excel',
        <String, dynamic>{'ano': filtro.ano, 'ateMes': filtro.ateMes},
        filtro.nomeExcel,
      );

  Future<ArquivoBaixado> excelCaixa(int ano) =>
      _baixar('/caixa/resumo/excel', <String, dynamic>{'ano': ano}, 'Caixa_$ano.xlsx');

  Future<ArquivoBaixado> _baixar(String caminho, Map<String, dynamic> parametros, String nomePadrao) async {
    try {
      final Response<List<int>> response = await _dio.get<List<int>>(
        caminho,
        queryParameters: parametros,
        options: Options(responseType: ResponseType.bytes),
      );
      final String? nome = nomeDoArquivo(response.headers.value('content-disposition'));
      return ArquivoBaixado(bytes: Uint8List.fromList(response.data ?? const <int>[]), nome: nome ?? nomePadrao);
    } on DioException catch (e) {
      throw _converter(e, bytes: true);
    }
  }

  /// O filename="..." do Content-Disposition, ou null se não houver.
  static String? nomeDoArquivo(String? contentDisposition) {
    if (contentDisposition == null) return null;
    final RegExpMatch? m = RegExp(r'filename="([^"]+)"').firstMatch(contentDisposition);
    return m?.group(1);
  }

  /// 400 vem como { "erros": { "campo": "mensagem" } }: junta as mensagens.
  /// No download o corpo do erro chega em bytes: é lido como JSON antes.
  /// O 401 continua com a mensagem padrão da chave de acesso.
  static ApiException _converter(DioException e, {bool bytes = false}) {
    final int? status = e.response?.statusCode;
    dynamic data = e.response?.data;
    if (data is List<int>) {
      try {
        data = jsonDecode(utf8.decode(data));
      } catch (_) {
        // não era JSON: segue com a mensagem pelo status
      }
    }
    if (status != 401 && data is Map) {
      final dynamic erros = data['erros'];
      if (erros is Map && erros.isNotEmpty) {
        return ApiException(erros.values.map((dynamic v) => v.toString()).join('\n'), statusCode: status);
      }
    }
    if (bytes && status != null && status != 401 && data is List<int>) {
      return ApiException('Não foi possível gerar a planilha (erro $status).', statusCode: status);
    }
    return ApiException.fromDioException(e);
  }
}
