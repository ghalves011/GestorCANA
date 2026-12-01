import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'app.dart';
import 'core/config/app_config.dart';
import 'core/config/modo_teste.dart';
import 'core/network/api_client.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  // Load the persisted base URL override (if any) before the app starts,
  // so every repository's Dio client is built pointing at the right
  // server from the very first frame. See core/config/app_config.dart.
  // Em debug, --dart-define=API_URL / API_KEY têm prioridade e NÃO são gravados
  // (ver core/config/modo_teste.dart). Em release, são ignorados.
  final ModoTeste modo = ModoTeste.atual;
  final ({String baseUrl, String apiKey}) conexao = await AppConfig.conexaoInicial(modo);

  if (modo.ativo) {
    // Nunca imprime a chave, só avisa de onde ela veio
    debugPrint('⚠️ Modo de teste: API alternativa em uso: ${conexao.baseUrl}'
        '${modo.apiKey != null ? ' (com a chave de acesso do --dart-define)' : ''}');
  }

  runApp(
    ProviderScope(
      overrides: <Override>[
        baseUrlProvider.overrideWith((Ref ref) => conexao.baseUrl),
        apiKeyProvider.overrideWith((Ref ref) => conexao.apiKey),
        modoTesteProvider.overrideWithValue(modo),
      ],
      child: const GestorCanaApp(),
    ),
  );
}
