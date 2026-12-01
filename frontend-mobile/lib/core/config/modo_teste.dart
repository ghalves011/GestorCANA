import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Modo de teste por linha de comando (só em DEBUG):
///
///   flutter run --dart-define=API_URL=http://localhost:8080 --dart-define=API_KEY=...
///
/// - Tem prioridade sobre o endereço e a chave salvos nas Configurações.
/// - NÃO grava nada nas Configurações: ao rodar sem os --dart-define, o app
///   volta a usar o que estava salvo.
/// - Em release (e profile) os valores são ignorados, mesmo que alguém os passe
///   no build. Mesmo assim, nunca use --dart-define com chave em `flutter build`.
///
/// Equivale ao -Dgestorcana.api.url do desktop.
class ModoTeste {
  const ModoTeste({this.apiUrl, this.apiKey});

  /// Nenhum valor de teste: o app usa as Configurações salvas.
  static const ModoTeste inativo = ModoTeste();

  /// Endereço vindo de --dart-define=API_URL, ou null.
  final String? apiUrl;

  /// Chave vinda de --dart-define=API_KEY, ou null. Nunca é gravada nem exibida.
  final String? apiKey;

  bool get ativo => apiUrl != null || apiKey != null;

  /// Regra pura (testável): fora do modo debug, sempre inativo.
  static ModoTeste resolver({required bool modoDebug, required String apiUrl, required String apiKey}) {
    if (!modoDebug) return inativo;
    final String url = apiUrl.trim().replaceAll(RegExp(r'/+$'), '');
    final String chave = apiKey.trim();
    return ModoTeste(apiUrl: url.isEmpty ? null : url, apiKey: chave.isEmpty ? null : chave);
  }

  /// Valores desta execução. kDebugMode é constante: em release o compilador
  /// descarta o ramo do modo de teste.
  static final ModoTeste atual = resolver(
    modoDebug: kDebugMode,
    apiUrl: const String.fromEnvironment('API_URL'),
    apiKey: const String.fromEnvironment('API_KEY'),
  );
}

/// Modo de teste ativo. Nos testes de widget pode ser trocado com overrideWithValue.
final Provider<ModoTeste> modoTesteProvider = Provider<ModoTeste>((Ref ref) => ModoTeste.atual);
