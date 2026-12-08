import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/features/reports/data/relatorio_repository.dart';
import 'package:gestorcana_mobile/features/reports/utils/exportador_excel.dart';

/// O exportador de verdade, com os plugins (pasta temporária e compartilhar) simulados.
void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late Directory temporario;
  final List<MethodCall> compartilhamentos = <MethodCall>[];
  const MethodChannel canalPasta = MethodChannel('plugins.flutter.io/path_provider');
  const MethodChannel canalShare = MethodChannel('dev.fluttercommunity.plus/share');

  setUp(() {
    temporario = Directory.systemTemp.createTempSync('gestorcana_excel_');
    compartilhamentos.clear();
    final TestDefaultBinaryMessenger mensageiro = TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    mensageiro.setMockMethodCallHandler(canalPasta, (MethodCall call) async => temporario.path);
    mensageiro.setMockMethodCallHandler(canalShare, (MethodCall call) async {
      compartilhamentos.add(call);
      return 'dev.fluttercommunity.plus/share/unavailable';
    });
  });

  tearDown(() {
    final TestDefaultBinaryMessenger mensageiro = TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    mensageiro.setMockMethodCallHandler(canalPasta, null);
    mensageiro.setMockMethodCallHandler(canalShare, null);
    temporario.deleteSync(recursive: true);
  });

  ArquivoBaixado planilha(List<int> bytes) =>
      ArquivoBaixado(bytes: Uint8List.fromList(bytes), nome: 'Inadimplentes_ate_2026-11.xlsx');

  test('Salva em <temporário>/relatorios com o nome da API; de novo, substitui', () async {
    const ExportadorExcel exportador = ExportadorExcel();

    final File primeiro = await exportador.salvarTemporario(planilha(<int>[1, 2, 3]));
    expect(primeiro.path, '${temporario.path}${Platform.pathSeparator}relatorios${Platform.pathSeparator}'
        'Inadimplentes_ate_2026-11.xlsx');
    expect(primeiro.readAsBytesSync(), <int>[1, 2, 3]);

    final File segundo = await exportador.salvarTemporario(planilha(<int>[9]));
    expect(segundo.path, primeiro.path);
    expect(segundo.readAsBytesSync(), <int>[9]);
  });

  test('Compartilhar manda o arquivo .xlsx com o tipo da planilha', () async {
    await const ExportadorExcel().compartilhar(planilha(<int>[0x50, 0x4B, 3, 4]));

    expect(compartilhamentos, hasLength(1));
    final Map<dynamic, dynamic> args = compartilhamentos.single.arguments as Map<dynamic, dynamic>;
    final List<dynamic> caminhos = args['paths'] as List<dynamic>;
    expect(caminhos.single as String, endsWith('Inadimplentes_ate_2026-11.xlsx'));
    expect(args['mimeTypes'], <String>[kMimeXlsx]);
    expect(args['subject'], 'Inadimplentes_ate_2026-11.xlsx');
  });
}
