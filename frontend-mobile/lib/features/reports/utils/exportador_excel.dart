import 'dart:io';

import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

import '../data/relatorio_repository.dart';

/// Content-Type do .xlsx (o mesmo que a API manda).
const String kMimeXlsx = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

/// "Exportar Excel" no celular: a planilha é montada na API (Apache POI) e baixada com a chave;
/// aqui ela é salva numa pasta temporária e entregue à tela de COMPARTILHAR do sistema, para o
/// tesoureiro mandar no WhatsApp, salvar no Drive ou abrir num app de planilha.
class ExportadorExcel {
  const ExportadorExcel();

  /// Grava em `<temporário>/relatorios/<nome>`. Um arquivo com o mesmo nome é substituído.
  Future<File> salvarTemporario(ArquivoBaixado arquivo) async {
    final Directory temporario = await getTemporaryDirectory();
    final Directory pasta = Directory('${temporario.path}${Platform.pathSeparator}relatorios');
    await pasta.create(recursive: true);
    final File destino = File('${pasta.path}${Platform.pathSeparator}${arquivo.nome}');
    return destino.writeAsBytes(arquivo.bytes, flush: true);
  }

  /// Salva e abre o "compartilhar" com o arquivo (XFile), já com o nome da planilha.
  Future<void> compartilhar(ArquivoBaixado arquivo) async {
    final File salvo = await salvarTemporario(arquivo);
    await Share.shareXFiles(
      <XFile>[XFile(salvo.path, mimeType: kMimeXlsx, name: arquivo.nome)],
      subject: arquivo.nome,
    );
  }
}
