import 'dart:async';
import 'dart:typed_data';

// The app uses Flutter’s bundled Material components.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import 'api.dart';
import 'common.dart';
import 'setup.dart';
import 'workspace.dart';

class ReviewPage extends StatefulWidget {
  const ReviewPage(this.workspace, this.id, {super.key});
  final Workspace workspace;
  final String id;
  @override
  State<ReviewPage> createState() => _ReviewPageState();
}

class _CriterionDraft {
  _CriterionDraft(Data row)
    : mark = TextEditingController(text: str(row['marks'])),
      evidence = TextEditingController(text: str(row['evidence'])),
      source = data(row['source']);
  final TextEditingController mark, evidence;
  Data source;
  void dispose() {
    mark.dispose();
    evidence.dispose();
  }
}

class _AnswerDraft {
  _AnswerDraft(Data answer)
    : transcript = TextEditingController(text: str(answer['ocr'])),
      remarks = TextEditingController(text: str(answer['remarks'])),
      score = TextEditingController(text: str(answer['score'])),
      page = integer(answer['page'], 1),
      manual = answer['manualReview'] == true,
      awards = List.generate(rows(answer['criteria']).length, (i) {
        final saved = rows(answer['awards'] ?? answer['draftAwards']);
        return _CriterionDraft(i < saved.length ? saved[i] : {});
      });
  final TextEditingController transcript, remarks, score;
  final List<_CriterionDraft> awards;
  int page;
  bool manual, dirty = false;
  void dispose() {
    transcript.dispose();
    remarks.dispose();
    score.dispose();
    for (final award in awards) {
      award.dispose();
    }
  }
}

class _ReviewPageState extends State<ReviewPage> {
  Workspace get workspace => widget.workspace;
  Data get script => workspace.script(widget.id);
  List<Data> get questions => answers(script);
  Data get answer => question < questions.length ? questions[question] : {};
  bool get writable => workspace.marker && editable(script);
  bool get segment =>
      (workspace.teacher || workspace.marker) && editable(script);
  String get path => scriptPath(widget.id);
  int get pageCount => integer(script['pages'], knownPages);
  int get actualQuestion => integer(answer['examQuestion'], question + 1);
  final drafts = <int, _AnswerDraft>{};
  _AnswerDraft get draft =>
      drafts.putIfAbsent(question, () => _AnswerDraft(answer));
  int knownPages = 1;
  int question = 0, page = 1, tab = 0;
  bool busy = false, polling = false;
  String? error, pendingJobKey;
  Future<Uint8List>? image;
  Timer? timer;
  Data job = {};
  Data get regionJob => data(answer['ocrJob']);
  bool get running => activeJob(job['state']);
  bool get anyRegionRunning =>
      questions.any((item) => activeJob(data(item['ocrJob'])['status']));

  @override
  void initState() {
    super.initState();
    job = rows(
      workspace.snapshot['jobs'],
    ).lastWhere((row) => row['script_id'] == widget.id, orElse: () => {});
    page = initialPage(answer);
    loadImage();
    if (script['pages'] == null && script.isNotEmpty) {
      workspace
          .call(() => workspace.api.get('$path/document-info'))
          .then((info) {
            if (mounted) setState(() => knownPages = integer(info['pages'], 1));
          })
          .catchError((Object failure) {
            if (mounted) setState(() => error = errorText(failure));
          });
    }
    timer = Timer.periodic(const Duration(seconds: 3), (_) {
      if (!busy && !polling && (running || anyRegionRunning)) {
        updateJob().catchError((Object failure) {
          if (mounted) setState(() => error = errorText(failure));
        });
      }
    });
  }

  @override
  void dispose() {
    timer?.cancel();
    for (final value in drafts.values) {
      value.dispose();
    }
    super.dispose();
  }

  int initialPage(Data item) {
    final sources = evidenceRegions(item);
    return sources.isEmpty
        ? integer(item['page'], 1)
        : integer(sources.first['page'], 1);
  }

  void loadImage() {
    image = script.isEmpty
        ? null
        : workspace.call(() => workspace.api.bytes('$path/pages/$page'));
    // The viewer may be on a different tab when the request completes.
    image?.then<void>((_) {}, onError: (Object _, StackTrace _) {});
  }

  void showPage(int next) {
    if (next < 1 || next > pageCount) return;
    setState(() {
      page = next;
      tab = 0;
      loadImage();
    });
  }

  void discardDraft(int index) {
    final previous = drafts.remove(index);
    if (previous != null) {
      WidgetsBinding.instance.addPostFrameCallback((_) => previous.dispose());
    }
  }

  void reconcile() {
    for (final entry in drafts.entries.toList()) {
      if (!entry.value.dirty || entry.key >= questions.length) {
        discardDraft(entry.key);
      }
    }
    if (question >= questions.length) question = 0;
  }

  Future<void> updateJob() async {
    if (polling) return;
    polling = true;
    try {
      final currentId = str(job['job_id']);
      final latest = currentId.isEmpty
          ? <String, dynamic>{}
          : await workspace.call(
              () => workspace.api.get('/api/v1/jobs/$currentId'),
            );
      await workspace.refresh();
      if (!mounted) return;
      final fromWorkspace = rows(
        workspace.snapshot['jobs'],
      ).lastWhere((row) => row['script_id'] == widget.id, orElse: () => {});
      setState(() {
        job = fromWorkspace['job_id'] == currentId && latest.isNotEmpty
            ? latest
            : fromWorkspace;
        reconcile();
      });
    } finally {
      polling = false;
    }
  }

  Future<void> perform(Future<void> Function() action) async {
    if (busy) return;
    setState(() {
      busy = true;
      error = null;
    });
    try {
      await action();
    } catch (failure) {
      if (mounted) {
        var message = errorText(failure);
        if (failure is ApiError && failure.status == 409) {
          message =
              '$message Your draft is still on this screen. Use Refresh before trying again.';
        }
        setState(() => error = message);
        notice(context, message);
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> startAssessment() async {
    pendingJobKey ??= requestKey();
    try {
      final result = await workspace.call(
        () => workspace.api.post('/api/v1/p33/script-assessments', {
          'script_id': widget.id,
          'rubric_version': script['rubricSetVersion'] ?? 'legacy',
        }, idempotencyKey: pendingJobKey),
      );
      if (mounted) {
        setState(() => job = result);
        notice(context, 'Automatic OCR and assessment queued.');
      }
      pendingJobKey = null;
    } on ApiError catch (failure) {
      if (failure.status >= 400 && failure.status < 500) pendingJobKey = null;
      rethrow;
    }
  }

  int? total(_AnswerDraft edit, bool criteria) {
    if (!criteria) return markCents(edit.score.text);
    final values = edit.awards
        .map((award) => markCents(award.mark.text))
        .toList();
    return values.isEmpty || values.contains(null)
        ? null
        : values.fold<int>(0, (sum, value) => sum + value!);
  }

  Future<void> saveQuestion(int index, {bool submit = false}) async {
    final item = questions[index];
    final edit = drafts.putIfAbsent(index, () => _AnswerDraft(item));
    final criterionScoring = item['scoringMode'] == 'CRITERIA';
    final available = evidenceRegions(item);
    if (!criterionScoring &&
            edit.score.text.trim().isNotEmpty &&
            markCents(edit.score.text) == null ||
        criterionScoring &&
            edit.awards.any(
              (a) =>
                  a.mark.text.trim().isNotEmpty &&
                  markCents(a.mark.text) == null,
            )) {
      throw ApiError(
        400,
        'Question ${integer(item['examQuestion'], index + 1)} needs marks with at most two decimal places.',
      );
    }
    final cents = total(edit, criterionScoring);
    if (submit && cents == null) {
      throw const ApiError(
        400,
        'Enter the marks for this question before submitting.',
      );
    }
    final maximum = markCents(str(item['maximum']));
    if (cents != null && maximum != null && cents > maximum) {
      throw const ApiError(400, 'The score exceeds the question maximum.');
    }
    final awards = <Data>[];
    if (criterionScoring) {
      final definitions = rows(item['criteria']);
      for (var i = 0; i < edit.awards.length; i++) {
        final entry = edit.awards[i];
        final mark = markCents(entry.mark.text);
        final cap = markCents(str(definitions[i]['marks']));
        if (mark != null && cap != null && mark > cap) {
          throw ApiError(400, 'Criterion ${i + 1} exceeds its maximum.');
        }
        final position = available.indexWhere(
          (source) => sameRegion(source, entry.source),
        );
        final source = position >= 0
            ? position
            : available.length == 1 && entry.source.isEmpty
            ? 0
            : null;
        if ((mark ?? 0) > 0 &&
            available.length > 1 &&
            source == null &&
            cents != null) {
          throw ApiError(400, 'Choose a source region for criterion ${i + 1}.');
        }
        awards.add({
          'marks': mark == null ? null : mark / 100,
          'evidence': entry.evidence.text.trim(),
          'region': source,
        });
      }
    }
    await workspace.change('$path/review', {
      'question': index + 1,
      'page': edit.page,
      'ocr': edit.transcript.text,
      'remarks': edit.remarks.text,
      'score': cents == null ? null : cents / 100,
      'awards': criterionScoring ? awards : null,
      'manualReview': edit.manual,
      'submit': submit,
    });
    edit.dirty = false;
  }

  Future<void> submitAll() async {
    FocusScope.of(context).unfocus();
    if (!await confirm(
      context,
      'Submit for moderation?',
      'The assigned moderator will review all questions and their evidence.',
      'Submit',
    )) {
      return;
    }
    for (final index in drafts.keys.toList()..sort()) {
      if (index != question && drafts[index]?.dirty == true) {
        try {
          await saveQuestion(index);
        } catch (_) {
          if (mounted) {
            setState(() {
              question = index;
              tab = 2;
            });
          }
          rethrow;
        }
      }
    }
    await saveQuestion(question, submit: true);
    if (mounted) notice(context, 'Submitted for moderation.');
  }

  Future<void> markRegion({int? index, Data? region}) async {
    final preview = image;
    if (preview == null) return;
    final bytes = await preview;
    if (!mounted) return;
    final selection = await Navigator.push<Rect>(
      context,
      MaterialPageRoute(
        builder: (_) => _RegionEditor(bytes, page, original: region),
      ),
    );
    if (selection == null || !mounted) return;
    await workspace.change('$path/region', {
      'question': question + 1,
      'page': page,
      'index': index ?? regions(answer).length,
      'x': selection.left,
      'y': selection.top,
      'width': selection.width,
      'height': selection.height,
    });
    if (mounted) {
      setState(reconcile);
      notice(context, 'Answer region saved.');
    }
  }

  Future<void> regionActions(int index, Data region) async {
    final sourcePage = integer(region['page'], 1);
    if (!segment || running || anyRegionRunning) {
      showPage(sourcePage);
      return;
    }
    final action = await showModalBottomSheet<String>(
      context: context,
      builder: (context) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: const Icon(Icons.visibility),
              title: Text('View page $sourcePage'),
              onTap: () => Navigator.pop(context, 'view'),
            ),
            ListTile(
              leading: const Icon(Icons.edit_outlined),
              title: const Text('Edit region'),
              onTap: () => Navigator.pop(context, 'edit'),
            ),
            ListTile(
              leading: const Icon(Icons.delete_outline),
              title: const Text('Remove region'),
              onTap: () => Navigator.pop(context, 'remove'),
            ),
          ],
        ),
      ),
    );
    if (!mounted || action == null) return;
    if (action == 'view') {
      showPage(sourcePage);
      return;
    }
    if (action == 'edit') {
      showPage(sourcePage);
      await markRegion(index: index, region: region);
    } else if (await confirm(
      context,
      'Remove this answer region?',
      'The marker can add another region on the original page.',
      'Remove',
    )) {
      await workspace.change('$path/region', {
        'question': question + 1,
        'page': sourcePage,
        'index': index,
        'remove': true,
      });
      if (mounted) setState(reconcile);
    }
  }

  Widget original(BuildContext context) {
    final manualRegions = regions(answer);
    return Section(
      title: 'Original handwriting',
      children: [
        Row(
          children: [
            IconButton(
              tooltip: 'Previous page',
              onPressed: page <= 1 ? null : () => showPage(page - 1),
              icon: const Icon(Icons.chevron_left),
            ),
            Expanded(
              child: Text(
                'Page $page of $pageCount',
                textAlign: TextAlign.center,
              ),
            ),
            IconButton(
              tooltip: 'Next page',
              onPressed: page >= pageCount ? null : () => showPage(page + 1),
              icon: const Icon(Icons.chevron_right),
            ),
          ],
        ),
        FutureBuilder<Uint8List>(
          key: ValueKey(page),
          future: image,
          builder: (context, snapshot) {
            if (snapshot.hasError) {
              return OutlinedButton.icon(
                onPressed: () => setState(loadImage),
                icon: const Icon(Icons.refresh),
                label: Text(errorText(snapshot.error!)),
              );
            }
            if (!snapshot.hasData) {
              return const Padding(
                padding: EdgeInsets.all(24),
                child: Center(child: CircularProgressIndicator()),
              );
            }
            final bytes = snapshot.data!;
            return InkWell(
              onTap: () => Navigator.push(
                context,
                MaterialPageRoute(
                  builder: (_) => Scaffold(
                    appBar: AppBar(title: Text('Original page $page')),
                    body: Center(
                      child: InteractiveViewer(
                        maxScale: 6,
                        child: Image.memory(bytes),
                      ),
                    ),
                  ),
                ),
              ),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxHeight: 520),
                child: Image.memory(
                  bytes,
                  fit: BoxFit.contain,
                  semanticLabel: 'Original page $page. Tap to zoom.',
                ),
              ),
            );
          },
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 4,
          children: [
            if (workspace.teacher ||
                (script['maskHeaderPercent'] == null &&
                    script['maskRegions'] == null &&
                    script['originalRestricted'] != true))
              OutlinedButton.icon(
                onPressed: busy
                    ? null
                    : () => perform(
                        () => download(
                          workspace,
                          '$path/document',
                          'answer-script.${switch (script['mime']) {
                            'image/jpeg' => 'jpg',
                            'image/png' => 'png',
                            _ => 'pdf',
                          }}',
                          str(script['mime'] ?? 'application/pdf'),
                        ),
                      ),
                icon: const Icon(Icons.download),
                label: const Text('Save original'),
              ),
            if (segment)
              OutlinedButton.icon(
                onPressed: busy || running || anyRegionRunning
                    ? null
                    : () => perform(markRegion),
                icon: const Icon(Icons.crop),
                label: const Text('Add answer region'),
              ),
            if (writable && manualRegions.isNotEmpty)
              OutlinedButton(
                onPressed: busy || running || anyRegionRunning
                    ? null
                    : () => perform(() async {
                        await workspace.change('$path/ocr', {
                          'question': question + 1,
                        });
                        if (mounted) setState(reconcile);
                      }),
                child: const Text('Run region OCR'),
              ),
          ],
        ),
        if (manualRegions.isNotEmpty)
          Wrap(
            spacing: 8,
            children: [
              for (var i = 0; i < manualRegions.length; i++)
                ActionChip(
                  label: Text(
                    'Region ${i + 1} · page ${manualRegions[i]['page']}',
                  ),
                  onPressed: busy
                      ? null
                      : () => perform(() => regionActions(i, manualRegions[i])),
                ),
            ],
          ),
      ],
    );
  }

  Widget suggestions() {
    final suggestion = data(answer['suggestion']);
    if (suggestion.isEmpty) return const SizedBox.shrink();
    return Section(
      title: suggestion['provisional'] == true
          ? 'Provisional OCR suggestions'
          : 'Rubric suggestions',
      children: [
        for (final criterion in rows(suggestion['criteria']))
          ListTile(
            contentPadding: EdgeInsets.zero,
            title: Text(
              '${criterion['label']} · ${criterion['score'] ?? 'Needs review'}',
            ),
            subtitle: Text(
              [
                str(criterion['evidence']),
                str(criterion['rationale']),
              ].where((s) => s.isNotEmpty).join('\n'),
            ),
            trailing: data(criterion['source']).isEmpty
                ? null
                : IconButton(
                    tooltip: 'See evidence page',
                    onPressed: () =>
                        showPage(integer(data(criterion['source'])['page'], 1)),
                    icon: const Icon(Icons.description_outlined),
                  ),
          ),
      ],
    );
  }

  Widget transcription() {
    final edit = draft;
    final candidate = str(regionJob['candidate']);
    final sourcePages = evidenceRegions(
      answer,
    ).map((entry) => integer(entry['page'], 1)).toSet();
    final confidence = rows(
      regionJob['sourceSpans'],
    ).map((span) => span['ocrConfidence']).whereType<num>().toList();
    final quality = confidence.isEmpty
        ? null
        : confidence.reduce((a, b) => a + b) / confidence.length;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Section(
          title: 'Verified transcription',
          children: [
            Field(
              'Bangla transcription',
              edit.transcript,
              lines: 7,
              limit: 30000,
              enabled: writable && !busy,
              onChanged: (_) => edit.dirty = true,
            ),
            if (regionJob.isNotEmpty)
              Text(
                '${jobLabel(regionJob['status'])}${quality == null ? '' : ' · Source OCR confidence ${quality.toStringAsFixed(1)}%'}',
              ),
            if (sourcePages.isNotEmpty)
              Wrap(
                spacing: 6,
                children: [
                  for (final sourcePage in sourcePages)
                    ActionChip(
                      label: Text('Original page $sourcePage'),
                      onPressed: () => showPage(sourcePage),
                    ),
                ],
              ),
            if (candidate.isNotEmpty)
              ExpansionTile(
                initiallyExpanded: edit.transcript.text.trim().isEmpty,
                tilePadding: EdgeInsets.zero,
                title: const Text('Original OCR draft'),
                children: [
                  SelectableText(candidate),
                  if (writable)
                    TextButton(
                      onPressed: busy
                          ? null
                          : () => setState(() {
                              edit.transcript.text = candidate;
                              edit.dirty = true;
                            }),
                      child: const Text('Use OCR draft'),
                    ),
                ],
              ),
          ],
        ),
        if (writable)
          FilledButton.tonal(
            onPressed: busy
                ? null
                : () => perform(() async {
                    await saveQuestion(question);
                    if (mounted) notice(context, 'Question saved.');
                  }),
            child: const Text('Save question'),
          ),
      ],
    );
  }

  Widget scriptOcr() {
    final pages = rows(script['automationPages']);
    return Section(
      title: 'Full script OCR',
      children: [
        if (pages.isEmpty)
          const Text(
            'Page transcriptions appear after automatic OCR processes the script.',
          ),
        for (final item in pages)
          ExpansionTile(
            tilePadding: EdgeInsets.zero,
            title: Text('Page ${item['page']}'),
            subtitle: Text(
              str(item['text']).isEmpty
                  ? 'Needs manual review'
                  : 'Text available',
            ),
            children: [
              SelectableText(str(item['text'])),
              Wrap(
                spacing: 8,
                children: [
                  TextButton(
                    onPressed: () => showPage(integer(item['page'], 1)),
                    child: const Text('View original'),
                  ),
                  if (writable && str(item['text']).isNotEmpty)
                    TextButton(
                      onPressed: busy
                          ? null
                          : () {
                              final edit = draft;
                              setState(() {
                                edit.transcript.text = [
                                  edit.transcript.text.trim(),
                                  str(item['text']),
                                ].where((text) => text.isNotEmpty).join('\n\n');
                                edit.dirty = true;
                                tab = 1;
                              });
                            },
                      child: const Text('Append to this answer'),
                    ),
                ],
              ),
            ],
          ),
      ],
    );
  }

  Widget scoring() {
    final item = answer;
    final edit = draft;
    final criteria = rows(item['criteria']);
    final available = evidenceRegions(item);
    final criterionScoring = item['scoringMode'] == 'CRITERIA';
    final cents = total(edit, criterionScoring);
    final rubric = str(item['rubricVersion']);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Section(
          title:
              'Question $actualQuestion · ${cents == null ? '—' : (cents / 100).toStringAsFixed(2)} / ${marksText(item['maximum'])}',
          children: [
            if (rubric.startsWith('RUB-'))
              TextButton.icon(
                onPressed: busy
                    ? null
                    : () => perform(
                        () => download(
                          workspace,
                          '/api/rubrics/$rubric/signed',
                          'signed-rubric.zip',
                          'application/zip',
                        ),
                      ),
                icon: const Icon(Icons.download),
                label: const Text('Save the signed rubric used'),
              ),
            if (!criterionScoring)
              Field(
                'Question score',
                edit.score,
                type: decimalKeyboard,
                enabled: writable && !busy,
                onChanged: (_) => setState(() => edit.dirty = true),
              ),
            for (
              var i = 0;
              criterionScoring && i < criteria.length && i < edit.awards.length;
              i++
            ) ...[
              const Divider(),
              Text(
                '${criteria[i]['text']} · Max ${criteria[i]['marks']}',
                style: const TextStyle(fontWeight: FontWeight.w700),
              ),
              if (str(criteria[i]['hint']).isNotEmpty)
                Text(str(criteria[i]['hint'])),
              const SizedBox(height: 10),
              Field(
                'Criterion ${i + 1} mark',
                edit.awards[i].mark,
                type: decimalKeyboard,
                enabled: writable && !busy,
                onChanged: (_) => setState(() => edit.dirty = true),
              ),
              Field(
                'Supporting excerpt',
                edit.awards[i].evidence,
                lines: 2,
                limit: 2000,
                enabled: writable && !busy,
                onChanged: (_) => edit.dirty = true,
              ),
              if (available.isNotEmpty)
                Choice<int>(
                  'Source region',
                  selectedSource(available, edit.awards[i].source),
                  {
                    for (var j = 0; j < available.length; j++)
                      j: 'Region ${j + 1} · Page ${available[j]['page']}',
                  },
                  writable && !busy
                      ? (next) {
                          if (next != null) {
                            setState(() {
                              edit.awards[i].source = available[next];
                              edit.dirty = true;
                            });
                          }
                        }
                      : null,
                ),
            ],
            Choice<int>(
              'Evidence page',
              edit.page,
              {for (var q = 1; q <= pageCount; q++) q: 'Page $q'},
              writable && !busy
                  ? (next) {
                      if (next != null) {
                        setState(() {
                          edit.page = next;
                          edit.dirty = true;
                        });
                      }
                    }
                  : null,
            ),
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('Mark manually from the original'),
              value: edit.manual,
              onChanged: writable && !busy
                  ? (value) => setState(() {
                      edit.manual = value;
                      edit.dirty = true;
                    })
                  : null,
            ),
            Field(
              'Remarks',
              edit.remarks,
              lines: 3,
              limit: 2000,
              enabled: writable && !busy,
              onChanged: (_) => edit.dirty = true,
            ),
            if (writable)
              const Text(
                'Explain manual review and changes to suggested marks in Remarks.',
              ),
          ],
        ),
        suggestions(),
        if (writable)
          Wrap(
            spacing: 8,
            runSpacing: 4,
            children: [
              OutlinedButton(
                onPressed: busy
                    ? null
                    : () => perform(() async {
                        await saveQuestion(question);
                        if (mounted) notice(context, 'Question saved.');
                      }),
                child: const Text('Save question'),
              ),
              OutlinedButton(
                onPressed: busy
                    ? null
                    : () => perform(() async {
                        if (edit.dirty) await saveQuestion(question);
                        await workspace.change('$path/suggestion', {
                          'question': question + 1,
                        });
                        if (mounted) setState(reconcile);
                      }),
                child: const Text('Refresh suggestions'),
              ),
              FilledButton(
                onPressed: busy ? null : () => perform(submitAll),
                child: const Text('Submit all questions'),
              ),
            ],
          ),
      ],
    );
  }

  int? selectedSource(List<Data> options, Data selected) {
    final found = options.indexWhere((row) => sameRegion(row, selected));
    return found >= 0
        ? found
        : options.length == 1 && selected.isEmpty
        ? 0
        : null;
  }

  Widget history() {
    final rowsOfHistory = rows(script['history']);
    final appeals = rows(script['appeals']);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Section(
          title: 'Review history',
          children: [
            if (rowsOfHistory.isEmpty) const Text('No decisions saved yet.'),
            for (final event in rowsOfHistory.reversed)
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: Text(str(event['action'])),
                subtitle: Text('${str(event['time'])} · ${str(event['user'])}'),
              ),
          ],
        ),
        if (appeals.isNotEmpty)
          Section(
            title: 'Appeals',
            children: [
              for (final appeal in appeals)
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: Text(str(appeal['status'])),
                  subtitle: Text(
                    [
                      str(appeal['reason']),
                      str(appeal['decisionReason']),
                    ].where((v) => v.isNotEmpty).join('\n'),
                  ),
                ),
            ],
          ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    if (questions.isEmpty) {
      return const AppPage(
        title: 'Script',
        children: [
          Section(
            children: [Text('This script is unavailable for your account.')],
          ),
        ],
      );
    }
    final items = [
      ('Original', Icons.description_outlined),
      ('OCR text', Icons.text_snippet_outlined),
      ('Marking', Icons.rule),
      ('Script OCR', Icons.layers_outlined),
      ('History', Icons.history),
    ];
    return AppPage(
      title: candidate(script),
      actions: [
        IconButton(
          tooltip: 'Refresh',
          onPressed: busy ? null : () => perform(updateJob),
          icon: const Icon(Icons.refresh),
        ),
      ],
      children: [
        Section(
          children: [
            Text(
              workspace.examName(script['exam']),
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                StatusTag(str(script['status'])),
                if (script['score'] != null)
                  Text(
                    '${marksText(script['score'])} / ${marksText(script['maximum'])} marks',
                  ),
              ],
            ),
            const SizedBox(height: 12),
            Choice<int>(
              'Answer',
              question,
              {
                for (var i = 0; i < questions.length; i++)
                  i: script['rubricScope'] == 0
                      ? 'Whole script'
                      : 'Question ${integer(questions[i]['examQuestion'], i + 1)}${drafts[i]?.dirty == true
                            ? ' · Unsaved'
                            : questions[i]['reviewed'] == true
                            ? ' · Saved'
                            : ''}',
              },
              busy
                  ? null
                  : (next) {
                      if (next != null && next != question) {
                        setState(() {
                          question = next;
                          page = initialPage(answer);
                          loadImage();
                        });
                      }
                    },
            ),
            if (workspace.teacher)
              Wrap(
                spacing: 8,
                children: [
                  OutlinedButton(
                    onPressed: busy
                        ? null
                        : () async {
                            await Navigator.push(
                              context,
                              MaterialPageRoute(
                                builder: (_) => ScriptSetup(
                                  workspace,
                                  script: script,
                                  assignmentOnly: true,
                                ),
                              ),
                            );
                            if (mounted) setState(reconcile);
                          },
                    child: const Text('Assign script'),
                  ),
                  if (rebindable(script))
                    OutlinedButton(
                      onPressed: busy
                          ? null
                          : () async {
                              final version = workspace.version;
                              await Navigator.push(
                                context,
                                MaterialPageRoute(
                                  builder: (_) =>
                                      ScriptSetup(workspace, script: script),
                                ),
                              );
                              if (mounted && version != workspace.version) {
                                setState(() {
                                  for (final index in drafts.keys.toList()) {
                                    discardDraft(index);
                                  }
                                  question = 0;
                                  page = initialPage(answer);
                                  loadImage();
                                });
                              }
                            },
                      child: const Text('Change exam or rubric'),
                    ),
                ],
              ),
            if (writable)
              FilledButton.icon(
                onPressed: busy || running || anyRegionRunning
                    ? null
                    : () => perform(startAssessment),
                icon: const Icon(Icons.document_scanner_outlined),
                label: const Text('Auto OCR & assess'),
              ),
            if (job.isNotEmpty) ...[
              const SizedBox(height: 8),
              Text(
                '${jobLabel(job['state'])} · ${job['progress'] ?? 0}%',
                semanticsLabel:
                    'Assessment ${jobLabel(job['state'])}, ${job['progress'] ?? 0} percent',
              ),
              TweenAnimationBuilder<double>(
                tween: Tween(
                  end: (integer(job['progress']) / 100).clamp(0.0, 1.0),
                ),
                duration: MediaQuery.disableAnimationsOf(context)
                    ? Duration.zero
                    : const Duration(milliseconds: 240),
                curve: Curves.easeOut,
                builder: (context, value, _) =>
                    LinearProgressIndicator(value: value),
              ),
            ],
          ],
        ),
        if (error != null)
          Section(
            children: [
              Text(
                error!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            ],
          ),
        Wrap(
          spacing: 6,
          runSpacing: 2,
          children: [
            for (var i = 0; i < items.length; i++)
              ChoiceChip(
                label: Text(items[i].$1),
                avatar: Icon(items[i].$2, size: 17),
                selected: tab == i,
                onSelected: (_) => setState(() => tab = i),
              ),
          ],
        ),
        const SizedBox(height: 10),
        switch (tab) {
          1 => transcription(),
          2 => scoring(),
          3 => scriptOcr(),
          4 => history(),
          _ => original(context),
        },
      ],
    );
  }
}

class _RegionEditor extends StatefulWidget {
  const _RegionEditor(this.bytes, this.page, {this.original});
  final Uint8List bytes;
  final int page;
  final Data? original;
  @override
  State<_RegionEditor> createState() => _RegionEditorState();
}

class _RegionEditorState extends State<_RegionEditor> {
  late final Future<double> ratio = decodeImageFromList(widget.bytes).then((
    image,
  ) {
    final result = image.width / image.height;
    image.dispose();
    return result;
  });
  Offset? anchor;
  late Rect? selection = widget.original == null
      ? null
      : Rect.fromLTWH(
          _number('x'),
          _number('y'),
          _number('width'),
          _number('height'),
        );
  double _number(String key) =>
      double.tryParse(str(widget.original?[key])) ?? 0;
  Offset normalized(Offset offset, Size size) => Offset(
    (offset.dx / size.width).clamp(0, 1),
    (offset.dy / size.height).clamp(0, 1),
  );

  @override
  Widget build(BuildContext context) => AppPage(
    title: 'Answer region · page ${widget.page}',
    children: [
      const Text(
        'Drag over the part of this page that answers the selected question.',
      ),
      const SizedBox(height: 12),
      FutureBuilder<double>(
        future: ratio,
        builder: (context, snapshot) {
          if (snapshot.hasError) {
            return const Text('This page could not be opened.');
          }
          if (!snapshot.hasData) {
            return const Center(child: CircularProgressIndicator());
          }
          return AspectRatio(
            aspectRatio: snapshot.data!,
            child: LayoutBuilder(
              builder: (context, constraints) {
                final size = constraints.biggest;
                final scale = selection == null
                    ? null
                    : Rect.fromLTRB(
                        selection!.left * size.width,
                        selection!.top * size.height,
                        selection!.right * size.width,
                        selection!.bottom * size.height,
                      );
                return GestureDetector(
                  onPanStart: (details) => setState(() {
                    anchor = normalized(details.localPosition, size);
                    selection = null;
                  }),
                  onPanUpdate: (details) => setState(() {
                    final start = anchor;
                    if (start != null) {
                      selection = Rect.fromPoints(
                        start,
                        normalized(details.localPosition, size),
                      );
                    }
                  }),
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      Image.memory(widget.bytes, fit: BoxFit.fill),
                      if (scale != null)
                        Positioned.fromRect(
                          rect: scale,
                          child: DecoratedBox(
                            decoration: BoxDecoration(
                              color: accent.withValues(alpha: 0.24),
                              border: Border.all(color: accent, width: 2),
                            ),
                          ),
                        ),
                    ],
                  ),
                );
              },
            ),
          );
        },
      ),
      const SizedBox(height: 12),
      FilledButton(
        onPressed:
            (selection?.width ?? 0) >= 0.01 && (selection?.height ?? 0) >= 0.01
            ? () => Navigator.pop(context, selection)
            : null,
        child: const Text('Save answer region'),
      ),
    ],
  );
}
