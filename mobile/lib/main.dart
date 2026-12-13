import 'dart:async';

// The app uses Flutter’s bundled Material components.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/foundation.dart';

import 'api.dart';
import 'common.dart';
import 'records.dart';
import 'setup.dart';
import 'workspace.dart';

void main() => runApp(const AssessmentApp());

class AssessmentApp extends StatefulWidget {
  const AssessmentApp({
    super.key,
    this.apiFactory = AssessmentApi.new,
    this.server,
  });
  final AssessmentApi Function(String) apiFactory;
  final String? server;

  @override
  State<AssessmentApp> createState() => _AssessmentAppState();
}

class _AssessmentAppState extends State<AssessmentApp> {
  final navigator = GlobalKey<NavigatorState>();
  final messages = GlobalKey<ScaffoldMessengerState>();
  Workspace? workspace;
  late String server =
      widget.server ??
      (defaultTargetPlatform == TargetPlatform.iOS
          ? const String.fromEnvironment('ASSESSMENT_BASE_URL')
          : defaultServer);

  void endSession() {
    final old = workspace;
    if (old == null || !mounted) return;
    navigator.currentState?.popUntil((route) => route.isFirst);
    setState(() => workspace = null);
    WidgetsBinding.instance.addPostFrameCallback((_) => old.dispose());
  }

  @override
  void dispose() {
    workspace?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Bangla Assessment',
    debugShowCheckedModeBanner: false,
    navigatorKey: navigator,
    scaffoldMessengerKey: messages,
    theme: ThemeData(
      useMaterial3: true,
      colorScheme: ColorScheme.fromSeed(seedColor: accent),
      scaffoldBackgroundColor: canvas,
      appBarTheme: const AppBarTheme(
        backgroundColor: canvas,
        foregroundColor: ink,
        centerTitle: false,
      ),
      cardTheme: CardThemeData(
        color: Colors.white,
        elevation: 0,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(10),
          side: const BorderSide(color: Color(0xFFE8E2EE)),
        ),
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: const Color(0xFFFCFAFE),
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(10),
          borderSide: const BorderSide(color: Color(0xFFE3DAEC)),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(10),
          borderSide: const BorderSide(color: Color(0xFFDCD2E8)),
        ),
        contentPadding: const EdgeInsets.symmetric(
          horizontal: 14,
          vertical: 15,
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          minimumSize: const Size(0, 48),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(10),
          ),
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          minimumSize: const Size(0, 44),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(10),
          ),
        ),
      ),
    ),
    home: workspace == null
        ? SignInPage(
            server: server,
            apiFactory: widget.apiFactory,
            signedIn: (api, snapshot, address) {
              setState(() {
                server = address;
                workspace = Workspace(api, snapshot, endSession);
              });
            },
          )
        : HomePage(workspace!),
  );
}

class SignInPage extends StatefulWidget {
  const SignInPage({
    super.key,
    required this.server,
    required this.apiFactory,
    required this.signedIn,
  });
  final String server;
  final AssessmentApi Function(String) apiFactory;
  final void Function(AssessmentApi, Data, String) signedIn;

  @override
  State<SignInPage> createState() => _SignInPageState();
}

class _SignInPageState extends State<SignInPage> {
  late final address = TextEditingController(text: widget.server);
  final email = TextEditingController();
  final password = TextEditingController();
  final otp = TextEditingController();
  bool hide = true, extra = false, busy = false;
  String? error, demoDomain;
  bool demoEnabled = true;
  Timer? demoDebounce;
  AssessmentApi? demoProbe;

  @override
  void initState() {
    super.initState();
    checkDemo();
  }

  Future<void> checkDemo() async {
    final selected = address.text.trim();
    if (selected.isEmpty) return;
    AssessmentApi? probe;
    try {
      probe = widget.apiFactory(selected);
      demoProbe = probe;
      final domain = await probe.demoDomain();
      if (mounted &&
          identical(demoProbe, probe) &&
          selected == address.text.trim()) {
        setState(() => demoDomain = domain);
      }
    } catch (_) {
      // The normal sign-in action will report connection errors if needed.
    } finally {
      if (identical(demoProbe, probe)) demoProbe = null;
      probe?.close();
    }
  }

  void changeAddress(String _) {
    demoDebounce?.cancel();
    demoProbe?.close();
    demoProbe = null;
    setState(() => demoDomain = null);
    demoDebounce = Timer(const Duration(milliseconds: 350), checkDemo);
  }

  @override
  void dispose() {
    demoDebounce?.cancel();
    demoProbe?.close();
    address.dispose();
    email.dispose();
    password.dispose();
    otp.dispose();
    super.dispose();
  }

  Future<void> login([String? demoRole]) async {
    if (demoRole != null && !demoEnabled) return;
    if (demoRole == null &&
        (email.text.trim().isEmpty || password.text.isEmpty)) {
      setState(() => error = 'Enter your school email and password.');
      return;
    }
    FocusScope.of(context).unfocus();
    setState(() {
      busy = true;
      error = null;
    });
    AssessmentApi? api;
    try {
      api = widget.apiFactory(address.text);
      final snapshot = await api.signIn(
        email: email.text,
        password: password.text,
        otp: otp.text,
        demoRole: demoRole,
      );
      if (!{'TEACHER', 'MARKER', 'MODERATOR'}.contains(snapshot['role'])) {
        throw const ApiError(403, 'This account has no assessment role.');
      }
      if (mounted) {
        widget.signedIn(api, snapshot, address.text.trim());
        api = null;
      }
    } catch (failure) {
      if (mounted) setState(() => error = errorText(failure));
    } finally {
      api?.close();
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final demo = demoDomain;
    return AppPage(
      title: 'Bangla Assessment',
      children: [
        const SizedBox(height: 8),
        Section(
          children: [
            const Align(
              alignment: Alignment.centerLeft,
              child: AssessmentIllustration('ROBOT', size: 70),
            ),
            const SizedBox(height: 16),
            Text(
              'Sign in',
              style: Theme.of(context).textTheme.headlineMedium
                  ?.copyWith(color: ink, fontWeight: FontWeight.w800),
            ),
            const SizedBox(height: 4),
            const Text('Bangla Handwritten Answer Assessment Assistant'),
            const SizedBox(height: 22),
            Field(
              'School email',
              email,
              type: TextInputType.emailAddress,
              enabled: !busy,
            ),
            Field(
              'Password',
              password,
              obscure: hide,
              enabled: !busy,
              trailing: IconButton(
                tooltip: hide ? 'Show password' : 'Hide password',
                onPressed: () => setState(() => hide = !hide),
                icon: Icon(
                  hide
                      ? Icons.visibility_outlined
                      : Icons.visibility_off_outlined,
                ),
              ),
            ),
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton(
                onPressed: busy ? null : () => setState(() => extra = !extra),
                child: Text(
                  extra ? 'Hide authenticator field' : 'Use authenticator code',
                ),
              ),
            ),
            if (extra)
              Field(
                'Authenticator code',
                otp,
                type: TextInputType.number,
                limit: 6,
                enabled: !busy,
              ),
            FilledButton(
              onPressed: busy ? null : () => login(),
              child: Text(busy ? 'Connecting…' : 'Sign in'),
            ),
            if (error != null)
              Padding(
                padding: const EdgeInsets.only(top: 12),
                child: Text(
                  error!,
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
              ),
          ],
        ),
        if (demo != null)
          Section(
            title: 'Try the demo',
            children: [
              SwitchListTile.adaptive(
                contentPadding: EdgeInsets.zero,
                title: const Text('Enable demo login'),
                value: demoEnabled,
                onChanged: (value) => setState(() => demoEnabled = value),
              ),
              if (demoEnabled) ...[
                Text(
                  demo == 'demo.local'
                      ? 'Choose a role in the shared test workspace.'
                      : 'Choose a role for local testing.',
                ),
                const SizedBox(height: 8),
                Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    for (final (role, label) in const [
                      ('TEACHER', 'Teacher'),
                      ('MODERATOR', 'Moderator'),
                      ('MARKER', 'Marker'),
                    ])
                      Padding(
                        padding: const EdgeInsets.only(bottom: 8),
                        child: OutlinedButton(
                          onPressed: busy ? null : () => login(role),
                          child: Padding(
                            padding: const EdgeInsets.symmetric(vertical: 8),
                            child: Row(
                              children: [
                                AssessmentIllustration(role, size: 42),
                                const SizedBox(width: 12),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Text('Demo $label'),
                                      Text(
                                        '${role.toLowerCase()}@$demo',
                                        style: Theme.of(context)
                                            .textTheme
                                            .bodySmall,
                                      ),
                                    ],
                                  ),
                                ),
                                const Icon(Icons.chevron_right, size: 18),
                              ],
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
              ],
            ],
          ),
        Section(
          children: [
            ExpansionTile(
              tilePadding: EdgeInsets.zero,
              title: const Text('Server connection'),
              initiallyExpanded: widget.server.isEmpty,
              subtitle: Text(
                address.text.isEmpty
                    ? 'Enter your HTTPS server address'
                    : address.text,
                overflow: TextOverflow.ellipsis,
              ),
              children: [
                Field(
                  'Server address',
                  address,
                  type: TextInputType.url,
                  enabled: !busy,
                  onChanged: changeAddress,
                ),
              ],
            ),
          ],
        ),
      ],
    );
  }
}

class HomePage extends StatefulWidget {
  const HomePage(this.workspace, {super.key});
  final Workspace workspace;
  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  bool refreshing = false;
  @override
  Widget build(BuildContext context) {
    final workspace = widget.workspace;
    final entries = <(String, IconData, Widget)>[
      if (workspace.teacher)
        ('Exams and rubrics', Icons.assignment_outlined, ExamsPage(workspace)),
      ('Answer scripts', Icons.description_outlined, ScriptsPage(workspace)),
      if (workspace.teacher)
        ('Upload scripts', Icons.upload_file, ScriptSetup(workspace)),
      if (workspace.moderator)
        (
          'Moderation',
          Icons.fact_check_outlined,
          ScriptsPage(workspace, moderation: true),
        ),
      if (workspace.reports)
        (
          'Results and appeals',
          Icons.summarize_outlined,
          ReportsPage(workspace),
        ),
      ('Verify signed bundle', Icons.verified_outlined, VerifyPage(workspace)),
      if (workspace.teacher) ('Audit log', Icons.history, AuditPage(workspace)),
    ];
    return ListenableBuilder(
      listenable: workspace,
      builder: (context, _) {
        final role = switch (workspace.role) {
          'TEACHER' => 'Teacher',
          'MARKER' => 'Marker',
          _ => 'Moderator',
        };
        final pending = workspace.scripts
            .where((row) => row['status'] == 'Pending Moderation')
            .length;
        final approved = workspace.scripts
            .where((row) => row['status'] == 'Approved')
            .length;
        return AppPage(
          title: 'Bangla Assessment',
          actions: [
            IconButton(
              tooltip: 'Refresh workspace',
              onPressed: refreshing
                  ? null
                  : () async {
                      setState(() => refreshing = true);
                      try {
                        await workspace.refresh();
                      } catch (failure) {
                        if (context.mounted) {
                          notice(context, errorText(failure));
                        }
                      } finally {
                        if (mounted) setState(() => refreshing = false);
                      }
                    },
              icon: const Icon(Icons.refresh),
            ),
            IconButton(
              tooltip: 'Sign out',
              onPressed: () async {
                if (await confirm(
                  context,
                  'Sign out?',
                  'End your assessment session on this device.',
                  'Sign out',
                )) {
                  try {
                    await workspace.signOut();
                  } on ApiError catch (_) {
                    // Local session is cleared even when the server is unreachable.
                  }
                }
              },
              icon: const Icon(Icons.logout),
            ),
          ],
          children: [
            Section(
              children: [
                Row(
                  children: [
                    AssessmentIllustration(workspace.role, size: 52),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Text(
                        '$role workspace',
                        style: Theme.of(context).textTheme.headlineSmall
                            ?.copyWith(color: ink, fontWeight: FontWeight.w700),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 4),
                Text(workspace.email),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    StatusTag('${workspace.scripts.length} scripts'),
                    StatusTag('$pending pending moderation'),
                    StatusTag('$approved approved'),
                  ],
                ),
              ],
            ),
            for (final (label, icon, page) in entries)
              Card(
                margin: const EdgeInsets.only(bottom: 8),
                child: ListTile(
                  minTileHeight: 62,
                  leading: Icon(icon, color: accent),
                  title: Text(label),
                  trailing: const Icon(Icons.chevron_right),
                  onTap: () => Navigator.push(
                    context,
                    MaterialPageRoute(builder: (_) => page),
                  ),
                ),
              ),
          ],
        );
      },
    );
  }
}
