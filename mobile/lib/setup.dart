// The app uses Flutter’s bundled Material components.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import 'api.dart';
import 'common.dart';
import 'workspace.dart';

class ExamsPage extends StatelessWidget {
  const ExamsPage(this.workspace, {super.key});
  final Workspace workspace;

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: workspace,
    builder: (context, _) => AppPage(
      title: 'Exams and rubrics',
      children: [
        FilledButton.icon(
          onPressed: () => Navigator.push(
            context,
            MaterialPageRoute(builder: (_) => ExamEditor(workspace)),
          ),
          icon: const Icon(Icons.add),
          label: const Text('Create exam'),
        ),
        const SizedBox(height: 12),
        if (workspace.exams.isEmpty)
          const Section(
            children: [Text('Create an exam to publish its first rubric.')],
          ),
        for (final exam in workspace.exams.reversed)
          Section(
            title: str(exam['name']),
            children: [
              Text(
                '${str(exam['reference'] ?? exam['id'])} · ${str(exam['date'])}',
              ),
              Text(
                '${str(exam['subject'])} · ${str(exam['questions'])} questions',
              ),
              const SizedBox(height: 8),
              Wrap(
                spacing: 8,
                runSpacing: 4,
                children: [
                  OutlinedButton(
                    onPressed: () => Navigator.push(
                      context,
                      MaterialPageRoute(
                        builder: (_) => ExamEditor(workspace, exam: exam),
                      ),
                    ),
                    child: const Text('Edit exam'),
                  ),
                  OutlinedButton(
                    onPressed: () => Navigator.push(
                      context,
                      MaterialPageRoute(
                        builder: (_) =>
                            RubricEditor(workspace, str(exam['id'])),
                      ),
                    ),
                    child: const Text('Rubrics'),
                  ),
                ],
              ),
            ],
          ),
      ],
    ),
  );
}

class _Pair {
  _Pair(String description, String maximum)
    : description = TextEditingController(text: description),
      maximum = TextEditingController(text: maximum);
  final TextEditingController description, maximum;
  void dispose() {
    description.dispose();
    maximum.dispose();
  }
}

class ExamEditor extends StatefulWidget {
  const ExamEditor(this.workspace, {this.exam, super.key});
  final Workspace workspace;
  final Data? exam;
  @override
  State<ExamEditor> createState() => _ExamEditorState();
}

class _ExamEditorState extends State<ExamEditor> {
  late final name = TextEditingController(text: str(widget.exam?['name']));
  late final subject = TextEditingController(
    text: str(widget.exam?['subject']),
  );
  late final reference = TextEditingController(
    text: str(widget.exam?['reference'] ?? widget.exam?['id']),
  );
  late DateTime date =
      DateTime.tryParse(str(widget.exam?['date'])) ?? DateTime.now();
  late final items = List.generate(integer(widget.exam?['questions'], 1), (i) {
    final saved = rows(widget.exam?['items']);
    if (i < saved.length) {
      return _Pair(str(saved[i]['description']), str(saved[i]['maximum']));
    }
    final criteria = rows(
      data(widget.exam?['questionRubrics'])['${i + 1}'] ??
          widget.exam?['criteria'],
    );
    final cents = criteria.fold(
      0,
      (sum, row) => sum + (markCents(str(row['marks'])) ?? 0),
    );
    return _Pair(
      widget.exam == null ? '' : 'Question ${i + 1}',
      cents == 0 ? '10' : (cents / 100).toString(),
    );
  });
  final retired = <_Pair>[];
  late int expected = widget.workspace.version;
  bool busy = false;
  String? error;

  @override
  void dispose() {
    for (final controller in [name, subject, reference]) {
      controller.dispose();
    }
    for (final item in [...items, ...retired]) {
      item.dispose();
    }
    super.dispose();
  }

  Future<void> save() async {
    FocusScope.of(context).unfocus();
    final descriptions = items
        .map((item) => item.description.text.trim())
        .toList();
    final maximums = items.map((item) => markCents(item.maximum.text)).toList();
    if (name.text.trim().isEmpty ||
        subject.text.trim().isEmpty ||
        !RegExp(
          r'^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$',
        ).hasMatch(reference.text.trim()) ||
        descriptions.any((value) => value.isEmpty) ||
        maximums.any((value) => value == null || value < 1 || value > 300000)) {
      setState(
        () => error =
            'Enter a name, subject, unique reference, and a description and valid maximum for every question.',
      );
      return;
    }
    setState(() {
      busy = true;
      error = null;
    });
    final exam = widget.exam;
    try {
      await widget.workspace.change(
        exam == null ? '/api/exams' : '/api/exams/${exam['id']}',
        {
          'name': name.text.trim(),
          'subject': subject.text.trim(),
          'reference': reference.text.trim(),
          'questions': items.length,
          'date': date.toIso8601String().split('T').first,
          'items': List.generate(
            items.length,
            (i) => {
              'description': descriptions[i],
              'maximum': maximums[i]! / 100,
            },
          ),
        },
        expected: expected,
      );
      if (mounted) {
        notice(context, exam == null ? 'Exam created.' : 'Exam updated.');
        Navigator.pop(context);
      }
    } catch (failure) {
      if (mounted) setState(() => error = errorText(failure));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => AppPage(
    title: widget.exam == null ? 'Create exam' : 'Edit exam',
    children: [
      Section(
        children: [
          Field('Exam name', name, limit: 120, enabled: !busy),
          Field('Subject', subject, limit: 80, enabled: !busy),
          Field('Exam reference', reference, limit: 64, enabled: !busy),
          OutlinedButton.icon(
            onPressed: busy
                ? null
                : () async {
                    final selected = await showDatePicker(
                      context: context,
                      initialDate: date,
                      firstDate: DateTime(1900),
                      lastDate: DateTime(2150),
                    );
                    if (selected != null && mounted) {
                      setState(() => date = selected);
                    }
                  },
            icon: const Icon(Icons.calendar_today),
            label: Text(
              'Exam date · ${date.toIso8601String().split('T').first}',
            ),
          ),
        ],
      ),
      for (var i = 0; i < items.length; i++)
        Section(
          key: ObjectKey(items[i]),
          title: 'Question ${i + 1}',
          children: [
            Field(
              'Question description',
              items[i].description,
              lines: 2,
              limit: 1000,
              enabled: !busy,
            ),
            Field(
              'Maximum marks',
              items[i].maximum,
              type: decimalKeyboard,
              enabled: !busy,
            ),
            if (items.length > 1 && i == items.length - 1)
              TextButton(
                onPressed: busy
                    ? null
                    : () => setState(() => retired.add(items.removeLast())),
                child: const Text('Remove last question'),
              ),
          ],
        ),
      OutlinedButton.icon(
        onPressed: busy || items.length >= 100
            ? null
            : () => setState(() => items.add(_Pair('', '10'))),
        icon: const Icon(Icons.add),
        label: const Text('Add question'),
      ),
      if (error != null)
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 8),
          child: Text(
            error!,
            style: TextStyle(color: Theme.of(context).colorScheme.error),
          ),
        ),
      FilledButton(
        onPressed: busy ? null : save,
        child: Text(
          busy
              ? 'Saving…'
              : widget.exam == null
              ? 'Create exam'
              : 'Save exam update',
        ),
      ),
    ],
  );
}

class _Criterion extends _Pair {
  _Criterion(Data row)
    : hint = TextEditingController(text: str(row['hint'])),
      super(str(row['text']), str(row['marks']));
  final TextEditingController hint;
  @override
  void dispose() {
    hint.dispose();
    super.dispose();
  }
}

class RubricEditor extends StatefulWidget {
  const RubricEditor(this.workspace, this.examId, {super.key});
  final Workspace workspace;
  final String examId;
  @override
  State<RubricEditor> createState() => _RubricEditorState();
}

class _RubricEditorState extends State<RubricEditor> {
  final criteria = <_Criterion>[];
  final retired = <_Criterion>[];
  int question = 1;
  bool busy = false;
  String? error;
  Data get exam => widget.workspace.exam(widget.examId);

  @override
  void initState() {
    super.initState();
    load();
  }

  void load() {
    retired.addAll(criteria);
    criteria.clear();
    final specific = data(exam['questionRubrics'])['$question'];
    criteria.addAll(
      rows(
        question == 0 ? exam['criteria'] : specific ?? exam['criteria'],
      ).map(_Criterion.new),
    );
    if (criteria.isEmpty) {
      final items = rows(exam['items']);
      final index = question == 0 ? 0 : question - 1;
      criteria.add(
        _Criterion({
          'marks': index < items.length ? items[index]['maximum'] : null,
        }),
      );
    }
  }

  @override
  void dispose() {
    for (final criterion in [...criteria, ...retired]) {
      criterion.dispose();
    }
    super.dispose();
  }

  Future<void> publish() async {
    FocusScope.of(context).unfocus();
    final counts = criteria.map((row) => markCents(row.maximum.text)).toList();
    if (counts.any((value) => value == null || value < 1 || value > 10000) ||
        criteria.any((row) => row.description.text.trim().isEmpty)) {
      setState(
        () => error =
            'Every criterion needs a label and a maximum between 0.01 and 100.',
      );
      return;
    }
    setState(() {
      busy = true;
      error = null;
    });
    try {
      await widget.workspace.change('/api/rubrics', {
        'exam': widget.examId,
        'question': question,
        'criteria': List.generate(
          criteria.length,
          (i) => {
            'text': criteria[i].description.text.trim(),
            'hint': criteria[i].hint.text.trim(),
            'marks': counts[i]! / 100,
          },
        ),
      });
      await widget.workspace.refresh();
      if (mounted) notice(context, 'Rubric published as a new signed version.');
    } catch (failure) {
      if (mounted) setState(() => error = errorText(failure));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final histories = rows(widget.workspace.snapshot['rubricHistory']).where(
      (row) => row['exam'] == widget.examId && row['question'] == question,
    );
    return AppPage(
      title: 'Rubrics',
      children: [
        Section(
          title: str(exam['name']),
          children: [
            Choice<int>(
              'Question',
              question,
              {
                0: 'Default for the exam',
                for (var q = 1; q <= integer(exam['questions']); q++)
                  q: 'Question $q',
              },
              busy
                  ? null
                  : (next) {
                      if (next != null) {
                        setState(() {
                          question = next;
                          error = null;
                          load();
                        });
                      }
                    },
            ),
            Text(
              'Total criterion marks · ${criteria.fold<int>(0, (sum, row) => sum + (markCents(row.maximum.text) ?? 0)) / 100}',
            ),
          ],
        ),
        for (var i = 0; i < criteria.length; i++)
          Section(
            key: ObjectKey(criteria[i]),
            title: 'Criterion ${i + 1}',
            children: [
              Field(
                'Scoring criterion',
                criteria[i].description,
                limit: 300,
                enabled: !busy,
              ),
              Field(
                'Maximum marks',
                criteria[i].maximum,
                type: decimalKeyboard,
                onChanged: (_) => setState(() {}),
                enabled: !busy,
              ),
              Field(
                'Expected evidence or hint',
                criteria[i].hint,
                lines: 2,
                limit: 300,
                enabled: !busy,
              ),
              if (criteria.length > 1)
                TextButton(
                  onPressed: busy
                      ? null
                      : () => setState(() => retired.add(criteria.removeAt(i))),
                  child: const Text('Remove criterion'),
                ),
            ],
          ),
        OutlinedButton.icon(
          onPressed: busy || criteria.length >= 30
              ? null
              : () => setState(() => criteria.add(_Criterion({}))),
          icon: const Icon(Icons.add),
          label: const Text('Add criterion'),
        ),
        if (error != null)
          Text(
            error!,
            style: TextStyle(color: Theme.of(context).colorScheme.error),
          ),
        FilledButton(
          onPressed: busy ? null : publish,
          child: Text(busy ? 'Publishing…' : 'Publish signed rubric'),
        ),
        if (histories.isNotEmpty) const SizedBox(height: 12),
        if (histories.isNotEmpty)
          Section(
            title: 'Signed versions',
            children: [
              for (final row in histories.toList().reversed)
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: Text(
                    str(
                      row['publishedAt'],
                    ).replaceFirst('T', ' ').split('.').first,
                  ),
                  subtitle: Text(str(row['id'])),
                  trailing: IconButton(
                    tooltip: 'Save signed rubric',
                    icon: const Icon(Icons.download),
                    onPressed: busy
                        ? null
                        : () async {
                            setState(() => busy = true);
                            try {
                              await download(
                                widget.workspace,
                                '/api/rubrics/${row['id']}/signed',
                                'signed-rubric.zip',
                                'application/zip',
                              );
                            } catch (failure) {
                              if (context.mounted) {
                                notice(context, errorText(failure));
                              }
                            } finally {
                              if (mounted) setState(() => busy = false);
                            }
                          },
                  ),
                ),
            ],
          ),
      ],
    );
  }
}

class _RubricOption {
  const _RubricOption(this.label, this.version);
  final String label;
  final String? version;
}

Map<int, _RubricOption> _rubricOptions(Data exam) {
  final pointers = data(exam['rubricPointers']);
  final overrides = data(exam['questionRubrics']);
  final items = rows(exam['items']);
  final count = integer(exam['questions']);
  final choices = <int, _RubricOption>{};
  if (pointers['0'] != null) {
    choices[0] = _RubricOption('Default rubric only', str(pointers['0']));
  }
  var compatible = 0;
  for (var q = 1; q <= count; q++) {
    final specific = overrides['$q'];
    final version = pointers['$q'] ?? (specific == null ? pointers['0'] : null);
    final criteria = rows(specific ?? exam['criteria']);
    final cents = criteria.fold<int>(
      0,
      (sum, row) => sum + (markCents(str(row['marks'])) ?? 0),
    );
    if (version != null &&
        (items.length < q ||
            cents == markCents(str(items[q - 1]['maximum'])))) {
      compatible++;
      choices[q] = _RubricOption('Question $q only', str(version));
    }
  }
  return {
    if (count > 0 && count == compatible)
      -1: const _RubricOption('Whole exam · all question rubrics', null),
    ...choices,
  };
}

class ScriptSetup extends StatefulWidget {
  const ScriptSetup(
    this.workspace, {
    this.script,
    this.assignmentOnly = false,
    super.key,
  });
  final Workspace workspace;
  final Data? script;
  final bool assignmentOnly;
  @override
  State<ScriptSetup> createState() => _ScriptSetupState();
}

class _ScriptSetupState extends State<ScriptSetup> {
  late String? exam = widget.script?['exam'] as String?;
  late int? scope = widget.script == null
      ? null
      : integer(widget.script?['rubricScope'], -1);
  late String? marker = initialAssignee('MARKER', 'marker');
  late String? moderator = initialAssignee('MODERATOR', 'moderator');
  final maskHeader = TextEditingController(text: '0');
  final maskRegions = TextEditingController();
  bool maskConfirmed = false;

  final selected = <(LocalFile, TextEditingController)>[];
  final retired = <TextEditingController>[];
  bool busy = false;
  String? error;
  bool get upload => widget.script == null;
  Map<String, String> people(String role) => {
    for (final row in rows(
      widget.workspace.snapshot['assignees'],
    ).where((row) => row['role'] == role))
      str(row['email']): str(row['email']),
  };
  String? initialAssignee(String role, String field) {
    final available = people(role);
    final assigned = str(widget.script?[field]);
    return available.containsKey(assigned)
        ? assigned
        : available.length == 1
        ? available.keys.single
        : null;
  }

  @override
  void initState() {
    super.initState();
    if (exam == null && widget.workspace.exams.length == 1) {
      exam = str(widget.workspace.exams.single['id']);
    }
  }

  @override
  void dispose() {
    maskHeader.dispose();
    maskRegions.dispose();
    for (final (file, controller) in selected) {
      DeviceFiles.discard(file);
      controller.dispose();
    }
    for (final controller in retired) {
      controller.dispose();
    }
    super.dispose();
  }

  Future<void> pick(bool camera) async {
    setState(() {
      busy = true;
      error = null;
    });
    try {
      final photo = camera ? await DeviceFiles.photo() : null;
      final files = camera ? [?photo] : await DeviceFiles.pick(multiple: true);
      if (!mounted || selected.length + files.length > 10) {
        for (final file in files) {
          DeviceFiles.discard(file);
        }
        if (mounted) {
          setState(() => error = 'Select at most 10 files per upload.');
        }
        return;
      }
      maskConfirmed = false;
      setState(
        () => selected.addAll(
          files.map((file) => (file, TextEditingController())),
        ),
      );
    } catch (failure) {
      if (mounted) setState(() => error = errorText(failure));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> save() async {
    final option = exam == null
        ? null
        : _rubricOptions(widget.workspace.exam(exam!))[scope];
    if ((!widget.assignmentOnly && option == null) ||
        ((widget.assignmentOnly || upload) &&
            (marker == null || moderator == null)) ||
        (upload && selected.isEmpty)) {
      setState(
        () => error =
            'Complete the exam, rubric, assignment and file fields shown on this page.',
      );
      return;
    }
    setState(() {
      busy = true;
      error = null;
    });
    try {
      final workspace = widget.workspace;
      if (upload) {
        await workspace.call(
          () => workspace.api.multipart(
            '/api/uploads',
            [
              MapEntry('version', '${workspace.version}'),
              MapEntry('exam', exam!),
              ...identityFields(
                maskHeader.text,
                maskRegions.text,
                maskConfirmed,
              ),
              if (scope != -1) MapEntry('rubricQuestion', '$scope'),
              if (option?.version != null)
                MapEntry('rubricVersion', option!.version!),
              MapEntry('marker', marker!),
              MapEntry('moderator', moderator!),
              if (selected.any((entry) => entry.$2.text.trim().isNotEmpty))
                for (final (_, code) in selected)
                  MapEntry('candidateTokens', code.text.trim()),
            ],
            'files',
            selected.map((entry) => entry.$1).toList(),
          ),
        );
        await workspace.refresh();
      } else if (widget.assignmentOnly) {
        await workspace.change(
          '${scriptPath(str(widget.script!['id']))}/assignment',
          {'marker': marker, 'moderator': moderator},
        );
      } else {
        await workspace
            .change('${scriptPath(str(widget.script!['id']))}/binding', {
              'exam': exam,
              'rubricQuestion': scope == -1 ? null : scope,
              'rubricVersion': option?.version,
            });
      }
      if (mounted) {
        notice(
          context,
          upload ? 'Answer scripts uploaded and assigned.' : 'Script updated.',
        );
        Navigator.pop(context);
      }
    } catch (failure) {
      if (mounted) setState(() => error = errorText(failure));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final options = _rubricOptions(widget.workspace.exam(exam ?? ''));
    return AppPage(
      title: upload
          ? 'Upload scripts'
          : widget.assignmentOnly
          ? 'Assign script'
          : 'Change exam or rubric',
      children: [
        Section(
          children: [
            if (!widget.assignmentOnly) ...[
              Choice<String>(
                'Exam',
                exam,
                {
                  for (final row in widget.workspace.exams)
                    str(row['id']): str(row['name']),
                },
                busy
                    ? null
                    : (value) => setState(() {
                        exam = value;
                        scope = null;
                      }),
              ),
              Choice<int>(
                'Assessment rubric',
                scope,
                options.map((key, value) => MapEntry(key, value.label)),
                busy ? null : (value) => setState(() => scope = value),
              ),
              if (exam != null && options.isEmpty)
                const Text(
                  'Publish a compatible rubric for this exam before uploading.',
                ),
            ],
            if (upload || widget.assignmentOnly) ...[
              Choice<String>(
                'Marker',
                marker,
                people('MARKER'),
                busy ? null : (value) => setState(() => marker = value),
              ),
              Choice<String>(
                'Moderator',
                moderator,
                people('MODERATOR'),
                busy ? null : (value) => setState(() => moderator = value),
              ),
            ],
          ],
        ),
        if (upload)
          Section(
            title: 'Answer documents',
            children: [
              Wrap(
                spacing: 8,
                runSpacing: 4,
                children: [
                  OutlinedButton.icon(
                    onPressed: busy ? null : () => pick(false),
                    icon: const Icon(Icons.attach_file),
                    label: const Text('Choose files'),
                  ),
                  OutlinedButton.icon(
                    onPressed: busy ? null : () => pick(true),
                    icon: const Icon(Icons.photo_camera_outlined),
                    label: const Text('Take photo'),
                  ),
                ],
              ),
              const Text('PDF, PNG or JPEG. Up to 20 MB per file.'),
              TextField(
                controller: maskHeader,
                enabled: !busy,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Hide top of every page (0–50%)',
                ),
                onChanged: (_) => setState(() => maskConfirmed = false),
              ),
              TextField(
                controller: maskRegions,
                enabled: !busy,
                maxLines: 3,
                maxLength: 64000,
                decoration: const InputDecoration(
                  labelText: 'Page-specific masks',
                  hintText: '1,5,0,60,12',
                ),
                onChanged: (_) => setState(() => maskConfirmed = false),
              ),
              const Text(
                'One box per line. Enter page, left, top, width, height. Pages start at 1. Use whole percentages from the top left. All files share the layout. Institutions require coverage on every page.',
              ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text(
                  'I checked every page. All identifiers are covered and no answer is hidden.',
                ),
                value: maskConfirmed,
                onChanged: busy
                    ? null
                    : (v) => setState(() => maskConfirmed = v ?? false),
              ),
              for (final entry in selected)
                ListTile(
                  key: ObjectKey(entry.$2),
                  contentPadding: EdgeInsets.zero,
                  title: Text(entry.$1.name),
                  subtitle: Field(
                    'Candidate code (optional)',
                    entry.$2,
                    limit: 40,
                    enabled: !busy,
                  ),
                  trailing: IconButton(
                    tooltip: 'Remove file',
                    icon: const Icon(Icons.close),
                    onPressed: busy
                        ? null
                        : () {
                            DeviceFiles.discard(entry.$1);
                            setState(() {
                              maskConfirmed = false;
                              selected.remove(entry);
                              retired.add(entry.$2);
                            });
                          },
                  ),
                ),
            ],
          ),
        if (error != null)
          Text(
            error!,
            style: TextStyle(color: Theme.of(context).colorScheme.error),
          ),
        FilledButton(
          onPressed: busy ? null : save,
          child: Text(
            busy
                ? 'Working…'
                : upload
                ? 'Upload and assign'
                : 'Save changes',
          ),
        ),
      ],
    );
  }
}

List<MapEntry<String, String>> identityFields(
  String header,
  String boxes,
  bool confirmed,
) {
  final percent = header.trim().isEmpty ? 0 : int.tryParse(header.trim());
  if (percent == null || percent < 0 || percent > 50) {
    throw const ApiError(400, 'Enter a whole header percentage from 0 to 50.');
  }
  if ((percent > 0 || boxes.trim().isNotEmpty) && !confirmed) {
    throw const ApiError(400, 'Confirm the identity masks before uploading.');
  }
  return [
    MapEntry('maskHeaderPercent', '$percent'),
    MapEntry('maskRegions', boxes.trim()),
    MapEntry('maskConfirmed', '$confirmed'),
  ];
}
