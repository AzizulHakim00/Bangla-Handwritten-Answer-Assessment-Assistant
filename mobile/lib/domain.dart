import 'api.dart';

List<Data> answers(Data script) {
  if (script['answers'] is List) return rows(script['answers']);
  return script.isEmpty ? [] : [script];
}

List<Data> regions(Data answer) => answer['regions'] is List
    ? rows(answer['regions'])
    : answer['region'] is Map
    ? [data(answer['region'])]
    : [];

bool sameRegion(Data a, Data b) => ['page', 'x', 'y', 'width', 'height'].every(
  (key) =>
      a[key] != null && num.tryParse(str(a[key])) == num.tryParse(str(b[key])),
);

List<Data> evidenceRegions(Data answer) {
  final result = regions(answer);
  for (final span in rows(data(answer['ocrJob'])['sourceSpans'])) {
    final source = data(span['source']);
    if (source.isNotEmpty &&
        !result.any((region) => sameRegion(region, source))) {
      result.add(source);
    }
  }
  return result;
}

bool editable(Data script) =>
    script.isNotEmpty &&
    !{'Approved', 'Pending Moderation'}.contains(script['status']);

bool rebindable(Data script) =>
    script['status'] == 'To Review' &&
    answers(script).every(
      (a) =>
          a['reviewed'] != true &&
          a['markRevision'] == null &&
          str(a['ocr']).trim().isEmpty &&
          (a['score'] == null ||
              (script['rubricScope'] == null &&
                  num.tryParse(str(a['score'])) == 0)),
    );

bool activeJob(Object? state) => state == 'PENDING' || state == 'RUNNING';

String jobLabel(Object? state) => switch (state) {
  'PENDING' => 'Queued',
  'RUNNING' => 'Processing',
  'NEEDS_REVIEW' => 'Ready to verify',
  'MANUAL_REVIEW' => 'Needs manual review',
  'COMPLETED' || 'SUCCEEDED' => 'OCR draft ready',
  'STALE' => 'Outdated',
  'FAILED' => 'Failed',
  _ => str(state),
};

int? markCents(String input) {
  final cleaned = input.trim().replaceAll(',', '.');
  final match = RegExp(r'^(\d{1,7})(?:\.(\d{0,2}))?$').firstMatch(cleaned);
  if (match == null) return null;
  return int.parse(match.group(1)!) * 100 +
      int.parse((match.group(2) ?? '').padRight(2, '0'));
}

String marksText(Object? amount) => switch (amount) {
  null => '—',
  _ => str(amount),
};

String candidate(Data script) => str(script['candidateToken'] ?? script['id']);
String scriptPath(String id) => '/api/scripts/${Uri.encodeComponent(id)}';
