import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/app.dart';
import 'package:gestorcana_mobile/core/config/app_config.dart';
import 'package:gestorcana_mobile/core/config/modo_teste.dart';
import 'package:gestorcana_mobile/core/network/api_client.dart';
import 'package:gestorcana_mobile/features/settings/screens/settings_screen.dart';
import 'package:shared_preferences/shared_preferences.dart';

// Valores falsos, só para teste. Nunca use a chave real aqui.
const String _urlTeste = 'http://localhost:8080';
const String _chaveTeste = 'chave-de-teste';
const String _urlSalva = 'http://servidor-salvo:8080';
const String _chaveSalva = 'chave-salva';

void main() {
  group('ModoTeste.resolver', () {
    test('em debug, usa os valores do --dart-define (sem barra final)', () {
      final ModoTeste m = ModoTeste.resolver(modoDebug: true, apiUrl: ' $_urlTeste/ ', apiKey: _chaveTeste);
      expect(m.ativo, isTrue);
      expect(m.apiUrl, _urlTeste);
      expect(m.apiKey, _chaveTeste);
    });

    test('em release, ignora os valores', () {
      final ModoTeste m = ModoTeste.resolver(modoDebug: false, apiUrl: _urlTeste, apiKey: _chaveTeste);
      expect(m.ativo, isFalse);
      expect(m.apiUrl, isNull);
      expect(m.apiKey, isNull);
    });

    test('sem --dart-define (valores vazios), fica inativo', () {
      expect(ModoTeste.resolver(modoDebug: true, apiUrl: '', apiKey: '  ').ativo, isFalse);
    });

    test('só a URL: a chave continua vindo das Configurações', () {
      final ModoTeste m = ModoTeste.resolver(modoDebug: true, apiUrl: _urlTeste, apiKey: '');
      expect(m.apiUrl, _urlTeste);
      expect(m.apiKey, isNull);
    });

    test('nos testes (sem --dart-define), o modo atual está inativo', () {
      expect(ModoTeste.atual.ativo, isFalse);
    });
  });

  group('AppConfig.conexaoInicial', () {
    setUp(() => SharedPreferences.setMockInitialValues(<String, Object>{
          'base_url_override': _urlSalva,
          'api_key': _chaveSalva,
        }));

    test('o modo de teste tem prioridade e NÃO grava nada nas Configurações', () async {
      const ModoTeste modo = ModoTeste(apiUrl: _urlTeste, apiKey: _chaveTeste);
      final ({String baseUrl, String apiKey}) c = await AppConfig.conexaoInicial(modo);
      expect(c.baseUrl, _urlTeste);
      expect(c.apiKey, _chaveTeste);

      // O que estava salvo continua igual
      expect(await AppConfig.getBaseUrl(), _urlSalva);
      expect(await AppConfig.getApiKey(), _chaveSalva);
    });

    test('sem modo de teste, usa o que está salvo', () async {
      final ({String baseUrl, String apiKey}) c = await AppConfig.conexaoInicial(ModoTeste.inativo);
      expect(c.baseUrl, _urlSalva);
      expect(c.apiKey, _chaveSalva);
    });

    test('só a URL de teste: a chave salva continua valendo', () async {
      final ({String baseUrl, String apiKey}) c =
          await AppConfig.conexaoInicial(const ModoTeste(apiUrl: _urlTeste));
      expect(c.baseUrl, _urlTeste);
      expect(c.apiKey, _chaveSalva);
    });
  });

  group('Aviso na tela', () {
    testWidgets('com o modo de teste, aparece a faixa MODO TESTE', (WidgetTester tester) async {
      await tester.pumpWidget(ProviderScope(
        overrides: <Override>[modoTesteProvider.overrideWithValue(const ModoTeste(apiUrl: _urlTeste))],
        child: const GestorCanaApp(),
      ));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('aviso-modo-teste')), findsOneWidget);
    });

    testWidgets('sem o modo de teste, não há faixa', (WidgetTester tester) async {
      await tester.pumpWidget(const ProviderScope(child: GestorCanaApp()));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('aviso-modo-teste')), findsNothing);
    });
  });

  group('Configurações no modo de teste', () {
    setUp(() => SharedPreferences.setMockInitialValues(<String, Object>{
          'base_url_override': _urlSalva,
          'api_key': _chaveSalva,
        }));

    testWidgets('mostra o aviso e os valores SALVOS (não os do --dart-define)', (WidgetTester tester) async {
      await tester.pumpWidget(ProviderScope(
        overrides: <Override>[
          modoTesteProvider.overrideWithValue(const ModoTeste(apiUrl: _urlTeste, apiKey: _chaveTeste)),
          baseUrlProvider.overrideWith((Ref ref) => _urlTeste),
          apiKeyProvider.overrideWith((Ref ref) => _chaveTeste),
        ],
        child: const MaterialApp(home: SettingsScreen()),
      ));
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('aviso-modo-teste-config')), findsOneWidget);
      expect(find.text(_urlSalva), findsOneWidget);
      expect(find.text(_urlTeste), findsNothing); // só aparece dentro do aviso, junto com "API "
      expect(find.textContaining('API $_urlTeste'), findsOneWidget);
    });

    testWidgets('salvar o endereço grava nas Configurações mas mantém a API de teste em uso',
        (WidgetTester tester) async {
      final ProviderContainer container = ProviderContainer(overrides: <Override>[
        modoTesteProvider.overrideWithValue(const ModoTeste(apiUrl: _urlTeste)),
        baseUrlProvider.overrideWith((Ref ref) => _urlTeste),
      ]);
      addTearDown(container.dispose);

      await tester.pumpWidget(UncontrolledProviderScope(
        container: container,
        child: const MaterialApp(home: SettingsScreen()),
      ));
      await tester.pumpAndSettle();

      await tester.enterText(find.byType(TextField).first, 'http://outro:8080');
      await tester.tap(find.text('Salvar'));
      await tester.pumpAndSettle();

      expect(await AppConfig.getBaseUrl(), 'http://outro:8080');
      expect(container.read(baseUrlProvider), _urlTeste);
    });
  });
}
