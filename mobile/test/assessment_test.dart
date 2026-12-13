import 'dart:ui' show Size;

import 'package:bangla_assessment/api.dart';
import 'package:bangla_assessment/main.dart';
import 'package:bangla_assessment/workspace.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';

class DemoApi extends AssessmentApi {
  DemoApi(super.origin);

  @override
  Future<String?> demoDomain() async =>
      origin.scheme == 'https' ? 'demo.local' : 'school.local';

  @override
  Future<Data> signIn({
    String email = '',
    String password = '',
    String otp = '',
    String? demoRole,
  }) async {
    return {
      'role': demoRole,
      'user': '${demoRole!.toLowerCase()}@school.local',
      'version': 1,
      'exams': <Data>[],
      'scripts': <Data>[],
      'assignees': <Data>[],
      'jobs': <Data>[],
    };
  }
}

void main() {
  test('rejects misleading loopback names and non-origin server URLs', () {
    for (final server in [
      'http://localhost.attacker.example',
      'http://127.0.0.1.attacker.example',
      'http://10.0.2.2.attacker.example',
      'https://school.example?token=secret',
      'https://school.example#fragment',
      'https://school.example/student',
      'https://user@school.example',
    ]) {
      expect(
        () => validateServer(server),
        throwsA(isA<ApiError>()),
        reason: server,
      );
    }
  });

  test('validates server origins and confines cleartext to Android local development', () {
    expect(
      validateServer('https://school.example/').origin,
      'https://school.example',
    );
    expect(validateServer(localServer).host, '127.0.0.1');
    expect(
      () => validateServer('http://192.168.0.4:8085'),
      throwsA(isA<ApiError>()),
    );
    expect(
      () => validateServer('https://school.example/path'),
      throwsA(isA<ApiError>()),
    );
    expect(
      () => validateServer('https://user:pass@school.example'),
      throwsA(isA<ApiError>()),
    );
  });

  test(
    'scores in hundredths and preserves the evidence order expected by Spring',
    () {
      expect(markCents('6.25')! + markCents('7.50')!, 1375);
      expect(markCents('7,50'), 750);
      expect(markCents('7.501'), isNull);
      expect(markCents('-1'), isNull);
      final first = {'page': 1, 'x': 0, 'y': 0, 'width': 1, 'height': 1};
      final second = {...first, 'page': 2};
      final result = evidenceRegions({
        'regions': [first],
        'ocrJob': {
          'sourceSpans': [
            {
              'source': {...first, 'x': 0.0},
            },
            {'source': second},
          ],
        },
      });
      expect(result.map((row) => row['page']).toList(), [1, 2]);
    },
  );

  testWidgets('iPhone opens the HTTPS setup without loopback login buttons', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);
    await tester.pumpWidget(const AssessmentApp());
    expect(find.text('Enter your HTTPS server address'), findsOneWidget);
    expect(find.text('Server address'), findsOneWidget);
    expect(find.text('Demo Teacher'), findsNothing);
  });

  testWidgets('HTTPS server advertises demo logins below school sign-in', (
    tester,
  ) async {
    await tester.pumpWidget(
      AssessmentApp(
        apiFactory: DemoApi.new,
        server: 'https://assessment.example',
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Demo Teacher'), findsOneWidget);
    expect(find.text('teacher@demo.local'), findsOneWidget);
    final toggle = find.text('Enable demo login');
    await tester.ensureVisible(toggle);
    await tester.tap(toggle);
    await tester.pumpAndSettle();
    for (final role in ['Teacher', 'Marker', 'Moderator']) {
      expect(find.text('Demo $role'), findsNothing);
    }
    await tester.tap(toggle);
    await tester.pumpAndSettle();
    expect(find.text('Demo Marker'), findsOneWidget);
    expect(
      tester.getTopLeft(find.text('Demo Teacher')).dy,
      greaterThan(tester.getTopLeft(find.text('Sign in').last).dy),
    );
  });

  for (final role in ['Teacher', 'Marker', 'Moderator']) {
    testWidgets('shows the correct assessment workspace for $role', (
      tester,
    ) async {
      await tester.pumpWidget(AssessmentApp(apiFactory: DemoApi.new));
      expect(find.text('School email'), findsOneWidget);
      expect(find.text('Authenticator code'), findsNothing);
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text('Demo $role'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Demo $role'));
      await tester.pumpAndSettle();
      expect(find.text('$role workspace'), findsOneWidget);
      expect(find.text('Answer scripts'), findsOneWidget);
      expect(
        find.text('Upload scripts'),
        role == 'Teacher' ? findsOneWidget : findsNothing,
      );
      expect(
        find.text('Moderation'),
        role == 'Moderator' ? findsOneWidget : findsNothing,
      );
      expect(tester.takeException(), isNull);
    });
  }

  for (final width in [320.0, 360.0, 440.0, 768.0]) {
    testWidgets('demo sign-in fits a $width pixel viewport with larger text', (
      tester,
    ) async {
      tester.view.physicalSize = Size(width, 956);
      tester.view.devicePixelRatio = 1;
      tester.platformDispatcher.textScaleFactorTestValue = 1.5;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
      await tester.pumpWidget(AssessmentApp(apiFactory: DemoApi.new));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text('Demo Marker'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Demo Marker'));
      await tester.pumpAndSettle();
      expect(find.text('Marker workspace'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  }
}
