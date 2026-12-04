import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'core/config/modo_teste.dart';
import 'core/theme/app_theme.dart';
import 'features/cash/screens/cash_screen.dart';
import 'features/contributions/screens/contributions_screen.dart';
import 'features/expenses/screens/expense_form_screen.dart';
import 'features/home/screens/finance_menu_screen.dart';
import 'features/home/screens/home_screen.dart';
import 'features/home/screens/matches_menu_screen.dart';
import 'features/matches/screens/attendance_selection_screen.dart';
import 'features/matches/screens/match_history_screen.dart';
import 'features/matches/screens/match_live_screen.dart';
import 'features/matches/screens/match_setup_screen.dart';
import 'features/players/screens/player_form_screen.dart';
import 'features/players/screens/player_search_screen.dart';
import 'features/settings/screens/settings_screen.dart';
import 'features/statistics/screens/statistics_screen.dart';

/// Named routes cover every screen from the desktop's menu structure
/// (plan §5). A few screens that always need rich non-serializable state
/// (a whole Partida, a selection result) are pushed via `extra` rather
/// than encoding that state into the URL, since they were never meant to
/// be deep-linkable — mirrors how the desktop opened them as modeless
/// child windows rather than top-level menu destinations.
final GoRouter appRouter = GoRouter(
  initialLocation: '/',
  routes: <RouteBase>[
    GoRoute(path: '/', builder: (BuildContext context, GoRouterState state) => const HomeScreen()),
    GoRoute(path: '/settings', builder: (BuildContext context, GoRouterState state) => const SettingsScreen()),
    GoRoute(path: '/partidas', builder: (BuildContext context, GoRouterState state) => const MatchesMenuScreen()),
    GoRoute(
      path: '/partidas/historico',
      builder: (BuildContext context, GoRouterState state) => const MatchHistoryScreen(),
    ),
    GoRoute(
      path: '/partidas/nova',
      builder: (BuildContext context, GoRouterState state) => const MatchSetupScreen(),
    ),
    GoRoute(
      path: '/partidas/live',
      builder: (BuildContext context, GoRouterState state) =>
          MatchLiveScreen(args: state.extra! as MatchLiveArgs),
    ),
    GoRoute(
      path: '/partidas/selecionar-jogadores',
      builder: (BuildContext context, GoRouterState state) =>
          AttendanceSelectionScreen(args: state.extra! as AttendanceSelectionArgs),
    ),
    GoRoute(
      path: '/financeiro',
      builder: (BuildContext context, GoRouterState state) => const FinanceMenuScreen(),
    ),
    GoRoute(
      path: '/contribuicoes',
      builder: (BuildContext context, GoRouterState state) => const ContributionsScreen(),
    ),
    // Abre direto numa despesa nova; a pesquisa é aberta de dentro do formulário
    GoRoute(
      path: '/despesas',
      builder: (BuildContext context, GoRouterState state) => const ExpenseFormScreen(),
    ),
    GoRoute(
      path: '/caixa',
      builder: (BuildContext context, GoRouterState state) => const CashScreen(),
    ),
    GoRoute(
      path: '/estatisticas',
      builder: (BuildContext context, GoRouterState state) => const StatisticsScreen(),
    ),
    GoRoute(
      path: '/jogadores/novo',
      builder: (BuildContext context, GoRouterState state) => const PlayerFormScreen(),
    ),
    GoRoute(
      path: '/jogadores/:id/editar',
      builder: (BuildContext context, GoRouterState state) =>
          PlayerFormScreen(jogadorId: int.parse(state.pathParameters['id']!)),
    ),
    GoRoute(
      path: '/jogadores/buscar',
      builder: (BuildContext context, GoRouterState state) => const PlayerSearchScreen(),
    ),
  ],
);

/// Idioma fixo do app (o público é todo brasileiro).
const Locale kLocaleApp = Locale('pt', 'BR');

/// Traduções do Material (DatePicker, diálogos), dos widgets (direção do texto)
/// e do Cupertino (menus de copiar/colar no iOS).
const List<LocalizationsDelegate<dynamic>> kDelegatesLocalizacao = <LocalizationsDelegate<dynamic>>[
  GlobalMaterialLocalizations.delegate,
  GlobalWidgetsLocalizations.delegate,
  GlobalCupertinoLocalizations.delegate,
];

class GestorCanaApp extends ConsumerWidget {
  const GestorCanaApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final bool modoTeste = ref.watch(modoTesteProvider).ativo;
    return MaterialApp.router(
      title: 'GestorCANA',
      debugShowCheckedModeBanner: false,
      theme: AppTheme.light(),
      routerConfig: appRouter,
      // Português do Brasil em tudo que o Flutter escreve sozinho: seletor de data
      // (meses, dias da semana, OK/Cancelar), dicas de botões, menus de texto etc.
      locale: kLocaleApp,
      supportedLocales: const <Locale>[kLocaleApp],
      localizationsDelegates: kDelegatesLocalizacao,
      // Aviso discreto, em todas as telas, quando a API/chave vem do --dart-define (só debug)
      builder: (BuildContext context, Widget? child) => modoTeste
          ? Banner(
              key: const Key('aviso-modo-teste'),
              message: 'MODO TESTE',
              location: BannerLocation.bottomStart,
              color: Colors.deepOrange,
              child: child!,
            )
          : child!,
    );
  }
}
