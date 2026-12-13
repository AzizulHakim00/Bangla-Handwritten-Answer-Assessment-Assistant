// The app uses Flutter’s bundled Material components.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import 'api.dart';
import 'common.dart';
import 'review.dart';
import 'setup.dart';
import 'workspace.dart';

class ScriptsPage extends StatefulWidget {
  const ScriptsPage(this.workspace, {super.key, this.moderation = false});
  final Workspace workspace;
  final bool moderation;
  @override
  State<ScriptsPage> createState() => _ScriptsPageState();
}

class _ScriptsPageState extends State<ScriptsPage> {
  final search = TextEditingController();
  String exam = '', status = '';
  bool busy = false;

  @override
  void dispose() {
    search.dispose();
    super.dispose();
  }

  Future<void> run(Future<void> Function() action) async {
    if (busy) return;
    setState(() => busy = true);
    try {
      await action();
    } catch (failure) {
      if (mounted) notice(context, errorText(failure));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> decision(Data script, bool approve) async {
    final String? reason;
    if (approve) {
      if (!await confirm(
        context,
        'Approve final marks?',
        'Approve the submitted revision for ${candidate(script)}.',
        'Approve',
      )) {
        return;
      }
      reason = null;
    } else {
      reason = await reasonDialog(context, 'Return for correction');
      if (reason == null) return;
    }
    final workspace = widget.workspace;
    await workspace.call(
      () => workspace.api.post('/api/v1/reviews', {
        'resource_id': script['submittedRevisionId'] ?? script['id'],
        'expected_version': workspace.version,
        'decision': approve ? 'APPROVE' : 'RECHECK',
        'reason': ?reason,
      }),
    );
    await workspace.refresh();
    if (mounted) {
      notice(
        context,
        approve ? 'Final marks approved.' : 'Returned to the marker.',
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final workspace = widget.workspace;
    final query = search.text.trim().toLowerCase();
    return ListenableBuilder(
      listenable: workspace,
      builder: (context, _) {
        final statuses =
            workspace.scripts
                .map((script) => str(script['status']))
                .toSet()
                .toList()
              ..sort();
        final visible = workspace.scripts.reversed.where(
          (script) =>
              (!widget.moderation ||
                  script['status'] == 'Pending Moderation') &&
              (exam.isEmpty || script['exam'] == exam) &&
              (status.isEmpty || script['status'] == status) &&
              (query.isEmpty ||
                  candidate(script).toLowerCase().contains(query) ||
                  str(script['id']).toLowerCase().contains(query)),
        );
        return AppPage(
          title: widget.moderation ? 'Moderation' : 'Answer scripts',
          actions: [
            IconButton(
              tooltip: 'Refresh',
              onPressed: busy ? null : () => run(workspace.refresh),
              icon: const Icon(Icons.refresh),
            ),
          ],
          refresh: () => run(workspace.refresh),
          children: [
            if (workspace.teacher && !widget.moderation) ...[
              FilledButton.icon(
                onPressed: busy
                    ? null
                    : () => Navigator.push(
                        context,
                        MaterialPageRoute(
                          builder: (_) => ScriptSetup(workspace),
                        ),
                      ),
                icon: const Icon(Icons.upload_file),
                label: const Text('Upload scripts'),
              ),
              const SizedBox(height: 12),
            ],
            Section(
              children: [
                Field(
                  'Search by candidate code or script ID',
                  search,
                  onChanged: (_) => setState(() {}),
                ),
                Choice<String>('Exam', exam, {
                  '': 'All exams',
                  for (final entry in workspace.exams)
                    str(entry['id']): str(entry['name']),
                }, (value) => setState(() => exam = value ?? '')),
                if (!widget.moderation)
                  Choice<String>('Status', status, {
                    '': 'All statuses',
                    for (final state in statuses) state: state,
                  }, (value) => setState(() => status = value ?? '')),
              ],
            ),
            if (visible.isEmpty)
              Section(
                children: [
                  Text(
                    widget.moderation
                        ? 'No submissions are waiting for moderation.'
                        : 'No scripts match these filters.',
                  ),
                ],
              ),
            for (final script in visible)
              Section(
                title: candidate(script),
                children: [
                  Text(workspace.examName(script['exam'])),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      StatusTag(str(script['status'])),
                      Text(
                        '${answers(script).length} ${answers(script).length == 1 ? 'answer' : 'answers'}',
                      ),
                      if (script['score'] != null)
                        Text('${script['score']} / ${script['maximum']} marks'),
                    ],
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    runSpacing: 4,
                    children: [
                      OutlinedButton(
                        onPressed: busy
                            ? null
                            : () => Navigator.push(
                                context,
                                MaterialPageRoute(
                                  builder: (_) =>
                                      ReviewPage(workspace, str(script['id'])),
                                ),
                              ),
                        child: Text(
                          widget.moderation
                              ? 'Review submission'
                              : 'Open script',
                        ),
                      ),
                      if (widget.moderation) ...[
                        OutlinedButton(
                          onPressed: busy
                              ? null
                              : () => run(() => decision(script, false)),
                          child: const Text('Return for correction'),
                        ),
                        FilledButton(
                          onPressed: busy
                              ? null
                              : () => run(() => decision(script, true)),
                          child: const Text('Approve final marks'),
                        ),
                      ],
                    ],
                  ),
                ],
              ),
          ],
        );
      },
    );
  }
}

class ReportsPage extends StatefulWidget {
  const ReportsPage(this.workspace, {super.key});
  final Workspace workspace;
  @override
  State<ReportsPage> createState() => _ReportsPageState();
}

class _ReportsPageState extends State<ReportsPage> {
  String exam = '';
  bool busy = false;

  Future<void> run(Future<void> Function() action) async {
    if (busy) return;
    setState(() => busy = true);
    try {
      await action();
    } catch (failure) {
      if (mounted) notice(context, errorText(failure));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> appeal(Data script, bool uphold) async {
    final reason = await reasonDialog(
      context,
      uphold ? 'Uphold prior decision' : 'Open appeal',
    );
    if (reason == null) return;
    await widget.workspace.change(
      '${scriptPath(str(script['id']))}/appeals${uphold ? '/resolve' : ''}',
      {'reason': reason},
    );
    if (mounted) {
      notice(context, uphold ? 'Appeal resolved.' : 'Appeal opened.');
    }
  }

  @override
  Widget build(BuildContext context) {
    final workspace = widget.workspace;
    return ListenableBuilder(
      listenable: workspace,
      builder: (context, _) {
        final approved = workspace.scripts.reversed.where(
          (row) =>
              (exam.isEmpty || row['exam'] == exam) &&
              (row['status'] == 'Approved' ||
                  data(row['approvedSnapshot']).isNotEmpty),
        );
        return AppPage(
          title: 'Results and appeals',
          refresh: () => run(workspace.refresh),
          children: [
            Section(
              title: 'Approved mark sheet',
              children: [
                Choice<String>('Exam filter', exam, {
                  '': 'All exams',
                  for (final row in workspace.exams)
                    str(row['id']): str(row['name']),
                }, busy ? null : (value) => setState(() => exam = value ?? '')),
                Wrap(
                  spacing: 8,
                  runSpacing: 4,
                  children: [
                    for (final (label, ext, name, mime) in const [
                      ('CSV', 'csv', 'approved-marks.csv', 'text/csv'),
                      ('PDF', 'pdf', 'approved-marks.pdf', 'application/pdf'),
                      (
                        'Signed bundle',
                        'zip',
                        'approved-marks-signed.zip',
                        'application/zip',
                      ),
                    ])
                      OutlinedButton.icon(
                        onPressed: busy || approved.isEmpty
                            ? null
                            : () => run(
                                () => download(
                                  workspace,
                                  '/api/exports/marks.$ext',
                                  name,
                                  mime,
                                  query: {if (exam.isNotEmpty) 'exam': exam},
                                ),
                              ),
                        icon: const Icon(Icons.download),
                        label: Text(label),
                      ),
                  ],
                ),
                if (busy) const LinearProgressIndicator(),
              ],
            ),
            if (approved.isEmpty)
              const Section(
                children: [Text('No approved results for this filter.')],
              ),
            for (final script in approved)
              Section(
                title: candidate(script),
                children: [
                  Text(workspace.examName(script['exam'])),
                  Text(
                    '${data(script['approvedSnapshot'])['score'] ?? script['score']} / ${data(script['approvedSnapshot'])['maximum'] ?? script['maximum']} approved marks',
                  ),
                  for (final record in rows(script['appeals']))
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      title: Text('Appeal · ${record['status']}'),
                      subtitle: Text(
                        [
                          str(record['reason']),
                          str(record['decisionReason']),
                        ].where((line) => line.isNotEmpty).join('\n'),
                      ),
                    ),
                  Wrap(
                    spacing: 8,
                    runSpacing: 4,
                    children: [
                      TextButton(
                        onPressed: busy
                            ? null
                            : () => Navigator.push(
                                context,
                                MaterialPageRoute(
                                  builder: (_) =>
                                      ReviewPage(workspace, str(script['id'])),
                                ),
                              ),
                        child: const Text('Open record'),
                      ),
                      if (script['status'] == 'Approved' &&
                          script['activeAppeal'] == null)
                        OutlinedButton(
                          onPressed: busy
                              ? null
                              : () => run(() => appeal(script, false)),
                          child: const Text('Open appeal'),
                        ),
                      if (workspace.moderator && script['activeAppeal'] != null)
                        FilledButton.tonal(
                          onPressed: busy
                              ? null
                              : () => run(() => appeal(script, true)),
                          child: const Text('Uphold prior decision'),
                        ),
                    ],
                  ),
                ],
              ),
          ],
        );
      },
    );
  }
}

class VerifyPage extends StatefulWidget {
  const VerifyPage(this.workspace, {super.key});
  final Workspace workspace;
  @override
  State<VerifyPage> createState() => _VerifyPageState();
}

class _VerifyPageState extends State<VerifyPage> {
  LocalFile? selected;
  String? result, error;
  bool busy = false;

  @override
  void dispose() {
    final file = selected;
    if (file != null) DeviceFiles.discard(file);
    super.dispose();
  }

  Future<void> run(bool verify) async {
    setState(() {
      busy = true;
      error = null;
      result = null;
    });
    try {
      if (verify) {
        final outcome = await widget.workspace.call(
          () => widget.workspace.api.multipart('/api/verify', [], 'file', [
            selected!,
          ]),
        );
        if (mounted) setState(() => result = str(outcome['status']));
      } else {
        final files = await DeviceFiles.pick(zip: true);
        if (files.isEmpty) return;
        if (!mounted) {
          DeviceFiles.discard(files.single);
          return;
        }
        if (selected != null) DeviceFiles.discard(selected!);
        setState(() => selected = files.single);
      }
    } catch (failure) {
      if (mounted) setState(() => error = errorText(failure));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => AppPage(
    title: 'Verify signed bundle',
    children: [
      Section(
        children: [
          const Text(
            'Select the original ZIP exported by the assessment server.',
          ),
          const SizedBox(height: 12),
          OutlinedButton.icon(
            onPressed: busy ? null : () => run(false),
            icon: const Icon(Icons.folder_open),
            label: const Text('Choose ZIP'),
          ),
          if (selected != null) Text(selected!.name),
          FilledButton(
            onPressed: busy || selected == null ? null : () => run(true),
            child: Text(busy ? 'Working…' : 'Verify bundle'),
          ),
          if (error != null)
            Text(
              error!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
        ],
      ),
      if (result != null)
        Section(
          title: 'Verification result',
          children: [
            Align(alignment: Alignment.centerLeft, child: StatusTag(result!)),
            const SizedBox(height: 8),
            Text(switch (result) {
              'VALID' => 'Valid signature and current revision.',
              'SUPERSEDED' =>
                'Valid signature. A newer revision has replaced this record.',
              'ALTERED' =>
                'The bundle contents or signature did not pass verification.',
              'UNKNOWN_KEY' => 'The issuer key is unknown.',
              'REVOKED_KEY' => 'The issuer key has been revoked.',
              'UNAVAILABLE' =>
                'The signed record is unavailable to this account.',
              _ => 'The server returned $result.',
            }),
          ],
        ),
    ],
  );
}

class AuditPage extends StatefulWidget {
  const AuditPage(this.workspace, {super.key});
  final Workspace workspace;
  @override
  State<AuditPage> createState() => _AuditPageState();
}

class _AuditPageState extends State<AuditPage> {
  static const pageSize = 25;
  int offset = 0;
  late Future<List<Data>> events = loadEvents();

  Future<List<Data>> loadEvents() => widget.workspace.call(
    () => widget.workspace.api.list(
      '/api/audit',
      query: {'offset': '$offset', 'limit': '${pageSize + 1}'},
    ),
  );

  void turn(int next) => setState(() {
    offset = next;
    events = loadEvents();
  });

  @override
  Widget build(BuildContext context) => FutureBuilder<List<Data>>(
    future: events,
    builder: (context, snapshot) => AppPage(
      title: 'Audit log',
      actions: [
        IconButton(
          tooltip: 'Refresh',
          onPressed: () => turn(0),
          icon: const Icon(Icons.refresh),
        ),
      ],
      children: [
        if (snapshot.connectionState != ConnectionState.done)
          const LinearProgressIndicator()
        else if (snapshot.hasError)
          Section(children: [Text(errorText(snapshot.error!))])
        else if (snapshot.data!.isEmpty)
          const Section(children: [Text('No audit entries.')])
        else
          Section(
            children: [
              for (final event in snapshot.data!.take(pageSize))
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: Text(str(event['action']).replaceAll('_', ' ')),
                  subtitle: Text(
                    [
                      event['time'],
                      event['user'] ?? event['actor'],
                      event['resource'] ?? event['resourceId'],
                      event['detail'] ?? event['revision'],
                    ].map(str).where((text) => text.isNotEmpty).join('\n'),
                  ),
                ),
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  TextButton(
                    onPressed: offset == 0
                        ? null
                        : () => turn(offset - pageSize),
                    child: const Text('Previous'),
                  ),
                  TextButton(
                    onPressed: snapshot.data!.length <= pageSize
                        ? null
                        : () => turn(offset + pageSize),
                    child: const Text('Next'),
                  ),
                ],
              ),
            ],
          ),
      ],
    ),
  );
}
