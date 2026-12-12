import 'dart:convert';
import 'dart:io';

import 'package:bangla_assessment/api.dart';
import 'package:bangla_assessment/domain.dart';

void check(bool success, String message) {
  if (!success) throw StateError(message);
}

// The PDF text layer gives the page-grouping test deterministic input.
String syntheticPdf(List<List<String>> pages) {
  final objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Count ${pages.length} /Kids [${List.generate(pages.length, (i) => '${4 + 2 * i} 0 R').join(' ')}] >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
  ];
  for (final lines in pages) {
    final content = objects.length + 2;
    objects.add(
      '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 3 0 R >> >> /Contents $content 0 R >>',
    );
    final stream =
        'BT /F1 24 Tf 54 700 Td\n${lines.map((line) => '($line) Tj').join('\n0 -54 Td\n')}\nET\n';
    objects.add('<< /Length ${stream.length} >>\nstream\n${stream}endstream');
  }
  var result = '%PDF-1.4\n';
  final offsets = ['0000000000 65535 f '];
  for (var i = 0; i < objects.length; i++) {
    offsets.add('${result.length.toString().padLeft(10, '0')} 00000 n ');
    result += '${i + 1} 0 obj\n${objects[i]}\nendobj\n';
  }
  final index = result.length;
  return '${result}xref\n0 ${offsets.length}\n${offsets.join('\n')}\ntrailer\n<< /Size ${offsets.length} /Root 1 0 R >>\nstartxref\n$index\n%%EOF\n';
}

Future<void> main(List<String> args) async {
  final server = args.isEmpty ? localServer : args.single;
  final teacher = AssessmentApi(server),
      marker = AssessmentApi(server),
      moderator = AssessmentApi(server);
  final temporary = await Directory.systemTemp.createTemp(
    'mobile-assessment-test',
  );
  final suffix = requestKey().substring(0, 8);
  final reference = 'MOB-$suffix';
  final token = 'ANDROID-$suffix'.toUpperCase();

  Future<Data> change(AssessmentApi api, String path, Data data) async {
    final snapshot = await api.workspace();
    return api.post(path, {...data, 'version': snapshot['version']});
  }

  try {
    final teacherLogin = await teacher.signIn(demoRole: 'TEACHER');
    check(teacherLogin['role'] == 'TEACHER', 'Teacher sign-in failed');
    final markerLogin = await marker.signIn(demoRole: 'MARKER');
    final moderatorLogin = await moderator.signIn(demoRole: 'MODERATOR');
    check(markerLogin['role'] == 'MARKER', 'Marker sign-in failed');
    check(moderatorLogin['role'] == 'MODERATOR', 'Moderator sign-in failed');
    final examFields = {
      'reference': reference,
      'name': 'Mobile workflow test',
      'subject': 'Bangla',
      'questions': 2,
      'date': '2026-12-02',
      'items': [
        {'description': 'Definition', 'maximum': 10},
        {'description': 'Inputs', 'maximum': 10},
      ],
    };
    final created = await change(teacher, '/api/exams', examFields);
    final exam = str(
      rows(
        created['exams'],
      ).singleWhere((row) => row['reference'] == reference)['id'],
    );
    final edited = await change(teacher, '/api/exams/$exam', {
      ...examFields,
      'name': 'Mobile workflow updated',
    });
    check(
      rows(edited['exams']).singleWhere((row) => row['id'] == exam)['name'] ==
          'Mobile workflow updated',
      'Exam edit did not persist',
    );
    final published = await change(teacher, '/api/rubrics', {
      'exam': exam,
      'question': 0,
      'criteria': [
        {'text': 'Explanation', 'marks': 10},
      ],
    });
    final initialRubric = data(
      rows(
        published['exams'],
      ).singleWhere((row) => row['id'] == exam)['rubricPointers'],
    )['0'];
    final updated = await change(teacher, '/api/rubrics', {
      'exam': exam,
      'question': 0,
      'criteria': [
        {'text': 'Relevant explanation', 'marks': 10},
      ],
    });
    final newRubric = data(
      rows(
        updated['exams'],
      ).singleWhere((row) => row['id'] == exam)['rubricPointers'],
    )['0'];
    check(
      initialRubric != newRubric,
      'Rubric update did not create a signed revision',
    );

    final pdf = await File('${temporary.path}/three-pages.pdf').writeAsString(
      syntheticPdf([
        ['Question 2: LIGHT ENERGY', '1. WATER IS REQUIRED'],
        ['CHLOROPHYLL ABSORBS LIGHT'],
        ['Question 1: FOOD PRODUCTION'],
      ]),
    );
    final uploaded = await teacher.multipart(
      '/api/uploads',
      [
        MapEntry('version', str((await teacher.workspace())['version'])),
        MapEntry('exam', exam),
        MapEntry('marker', str(markerLogin['user'])),
        MapEntry('moderator', str(moderatorLogin['user'])),
        MapEntry('candidateTokens', token),
      ],
      'files',
      [LocalFile(pdf.path, 'three-pages.pdf', await pdf.length())],
    );
    final scriptId = str(
      rows(
        uploaded['scripts'],
      ).singleWhere((row) => row['candidateToken'] == token)['id'],
    );
    final path = scriptPath(scriptId);
    Future<Data> script(AssessmentApi api) async => rows(
      (await api.workspace())['scripts'],
    ).singleWhere((row) => row['id'] == scriptId);

    final assigned = await script(marker);
    check(
      assigned['exam'] == exam &&
          answers(assigned).every((row) => row['rubricVersion'] == newRubric),
      'Upload lost its selected exam or rubric',
    );
    check(
      (await marker.get('$path/document-info'))['pages'] == 3,
      'Document page count differs',
    );
    check(
      (await marker.bytes('$path/pages/3')).first == 137,
      'Original page did not render as PNG',
    );
    final jobKey = requestKey();
    final input = {
      'script_id': scriptId,
      'rubric_version': assigned['rubricSetVersion'],
    };
    final job = await marker.post(
      '/api/v1/p33/script-assessments',
      input,
      idempotencyKey: jobKey,
    );
    final duplicate = await marker.post(
      '/api/v1/p33/script-assessments',
      input,
      idempotencyKey: jobKey,
    );
    check(
      job['job_id'] == duplicate['job_id'],
      'Automatic assessment retry created a duplicate',
    );
    var current = job;
    for (var i = 0; i < 60 && activeJob(current['state']); i++) {
      await Future<void>.delayed(const Duration(seconds: 2));
      current = await marker.get('/api/v1/jobs/${job['job_id']}');
    }
    check(
      current['state'] == 'NEEDS_REVIEW' && current['progress'] == 100,
      'Automatic assessment did not complete',
    );
    final recognized = await script(marker);
    final questions = answers(recognized);
    check(
      rows(recognized['automationPages']).length == 3,
      'Not all three page drafts were saved',
    );
    final q1 = evidenceRegions(questions[0]);
    final q2 = evidenceRegions(questions[1]);
    check(
      q1.any((row) => row['page'] == 3),
      'Question 1 was not grouped from page 3',
    );
    check(
      q2.any((row) => row['page'] == 1) && q2.any((row) => row['page'] == 2),
      'Question 2 lost a continuation page',
    );
    Future<Data> award(
      int question, {
      bool submit = false,
    }) => change(marker, '$path/review', {
      'question': question,
      'page': question == 1 ? 3 : 2,
      'ocr': question == 1
          ? 'উদ্ভিদ নিজের খাদ্য তৈরির প্রক্রিয়া সম্পন্ন করে।'
          : 'পানি ও কার্বন ডাই-অক্সাইডের সঙ্গে সূর্যের আলো প্রয়োজন।',
      'remarks':
          'Verified the original synthetic answer and awarded partial credit.',
      'score': question == 1 ? 6.25 : 7.50,
      'submit': submit,
      'manualReview': false,
      'awards': [
        {
          'marks': question == 1 ? 6.25 : 7.50,
          'evidence': question == 1 ? 'খাদ্য তৈরির প্রক্রিয়া' : 'সূর্যের আলো',
          'region': (question == 1 ? q1 : q2).indexWhere(
            (row) => row['page'] == (question == 1 ? 3 : 2),
          ),
        },
      ],
    });
    await award(1);
    await award(2);
    check(
      answers(await script(marker)).map((item) => item['score']).join(',') ==
          '6.25,7.5',
      'Marks did not persist after reload',
    );
    await award(2, submit: true);
    check(
      (await script(moderator))['status'] == 'Pending Moderation',
      'Submission did not reach the moderator',
    );
    Future<Data> decision(String value, {String? reason}) async {
      final state = await moderator.workspace();
      return moderator.post('/api/v1/reviews', {
        'resource_id': scriptId,
        'expected_version': state['version'],
        'decision': value,
        'reason': ?reason,
      });
    }

    await decision('RECHECK', reason: 'Confirm the page 2 evidence.');
    check(
      rows((await script(marker))['history']).any(
        (row) => str(row['action']).contains('Confirm the page 2 evidence.'),
      ),
      'Return reason is missing',
    );
    await award(2, submit: true);
    await decision('APPROVE');
    final approved = await script(teacher);
    check(
      approved['status'] == 'Approved' && approved['score'] == 13.75,
      'Approved grade differs from 13.75/20',
    );
    final csv = utf8.decode(
      await teacher.bytes('/api/exports/marks.csv', query: {'exam': exam}),
    );
    check(
      csv.contains(token) && csv.contains('13.75'),
      'CSV is missing the approved result',
    );
    final exported = await teacher.bytes(
      '/api/exports/marks.zip',
      query: {'exam': exam},
    );
    final zip = await File(
      '${temporary.path}/signed.zip',
    ).writeAsBytes(exported);
    final bundle = LocalFile(zip.path, 'signed.zip', exported.length);
    Future<void> verify() async => check(
      (await moderator.multipart('/api/verify', [], 'file', [
            bundle,
          ]))['status'] ==
          'VALID',
      'Signed report is invalid',
    );
    await verify();
    await change(teacher, '$path/appeals', {'reason': 'Recheck question 2.'});
    await change(moderator, '$path/appeals/resolve', {
      'reason': 'Source on page 2 supports the award.',
    });
    await verify();
    final audit = await teacher.list('/api/audit', query: {'limit': '100'});
    check(
      audit.any((row) => row['action'] == 'MARKS_APPROVED') &&
          audit.any((row) => row['action'] == 'APPEAL_UPHELD'),
      'Audit lacks approval or appeal resolution',
    );
    await teacher.signOut();
    await marker.signOut();
    await moderator.signOut();
    stdout.writeln(
      'Pass: three roles, signed rubric update, three-page OCR, marks 13.75/20, return, approve, signed reports, appeal, audit.',
    );
  } finally {
    teacher.close();
    marker.close();
    moderator.close();
    await temporary.delete(recursive: true);
  }
}
