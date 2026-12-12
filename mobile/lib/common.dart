// The app uses Flutter’s bundled Material components.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'api.dart';
import 'workspace.dart';

const ink = Color(0xFF292533);
const accent = Color(0xFF6644D9);
const canvas = Color(0xFFF7F6F8);

void notice(BuildContext context, String message) {
  ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
}

String errorText(Object error) => switch (error) {
  ApiError() => error.message,
  PlatformException() =>
    error.message ?? 'The device could not complete that file action.',
  FormatException() => 'The server returned an unexpected response.',
  _ => 'The operation could not be completed. Try again.',
};

class AppPage extends StatelessWidget {
  const AppPage({
    super.key,
    required this.title,
    required this.children,
    this.actions,
    this.refresh,
  });
  final String title;
  final List<Widget> children;
  final List<Widget>? actions;
  final Future<void> Function()? refresh;

  @override
  Widget build(BuildContext context) {
    final list = PageContent(children: children);
    return Scaffold(
      appBar: AppBar(title: Text(title), actions: actions),
      body: SafeArea(
        top: false,
        child: refresh == null
            ? list
            : RefreshIndicator(onRefresh: refresh!, child: list),
      ),
    );
  }
}

class PageContent extends StatelessWidget {
  const PageContent({super.key, required this.children});
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final content = ListView(
      physics: const AlwaysScrollableScrollPhysics(),
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
      children: [
        Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 920),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: children,
            ),
          ),
        ),
      ],
    );
    if (MediaQuery.disableAnimationsOf(context)) return content;
    return TweenAnimationBuilder<double>(
      tween: Tween(begin: 0, end: 1),
      duration: const Duration(milliseconds: 320),
      curve: Curves.easeOutCubic,
      child: content,
      builder: (context, progress, child) => Opacity(
        opacity: progress,
        child: Transform.translate(
          offset: Offset(0, 8 * (1 - progress)),
          child: child,
        ),
      ),
    );
  }
}

class Section extends StatelessWidget {
  const Section({super.key, this.title, required this.children});
  final String? title;
  final List<Widget> children;
  @override
  Widget build(BuildContext context) => Card(
    margin: const EdgeInsets.only(bottom: 12),
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (title != null) ...[
            Text(
              title!,
              style: Theme.of(context).textTheme.titleMedium
                  ?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 12),
          ],
          ...children,
        ],
      ),
    ),
  );
}

class Field extends StatelessWidget {
  const Field(
    this.label,
    this.controller, {
    super.key,
    this.lines = 1,
    this.type,
    this.limit,
    this.enabled = true,
    this.obscure = false,
    this.onChanged,
    this.trailing,
  });

  final String label;
  final TextEditingController controller;
  final int lines;
  final TextInputType? type;
  final int? limit;
  final bool enabled, obscure;
  final ValueChanged<String>? onChanged;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: 12),
    child: TextField(
      controller: controller,
      maxLines: lines,
      keyboardType: type,
      readOnly: !enabled,
      obscureText: obscure,
      onChanged: onChanged,
      inputFormatters: limit == null
          ? null
          : [LengthLimitingTextInputFormatter(limit!)],
      decoration: InputDecoration(
        labelText: label,
        alignLabelWithHint: lines > 1,
        suffixIcon: trailing,
      ),
    ),
  );
}

class Choice<T> extends StatelessWidget {
  const Choice(this.label, this.value, this.options, this.changed, {super.key});
  final String label;
  final T? value;
  final Map<T, String> options;
  final ValueChanged<T?>? changed;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: 12),
    child: DropdownButtonFormField<T>(
      key: ValueKey((label, value)),
      initialValue: options.containsKey(value) ? value : null,
      isExpanded: true,
      decoration: InputDecoration(labelText: label),
      items: options.entries
          .map(
            (entry) => DropdownMenuItem(
              value: entry.key,
              child: Text(entry.value, overflow: TextOverflow.ellipsis),
            ),
          )
          .toList(),
      onChanged: changed,
    ),
  );
}

class StatusTag extends StatelessWidget {
  const StatusTag(this.status, {super.key});
  final String status;

  @override
  Widget build(BuildContext context) {
    final (foreground, background) = switch (status) {
      'Approved' ||
      'VALID' => (const Color(0xFF065746), const Color(0xFFD4F1E3)),
      'Pending Moderation' => (
        const Color(0xFF124681),
        const Color(0xFFDAEAFE),
      ),
      'Returned' ||
      'Appeal Open' => (const Color(0xFF8E3428), const Color(0xFFFFE2DB)),
      _ => (const Color(0xFF694914), const Color(0xFFFFEBC8)),
    };
    return AnimatedContainer(
      duration: MediaQuery.disableAnimationsOf(context)
          ? Duration.zero
          : const Duration(milliseconds: 180),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
        child: Text(
          status,
          style: TextStyle(
            color: foreground,
            fontSize: 12,
            fontWeight: FontWeight.w700,
          ),
        ),
      ),
    );
  }
}

Future<String?> reasonDialog(BuildContext context, String title) async {
  final controller = TextEditingController();
  final result = await showDialog<String>(
    context: context,
    builder: (context) => AlertDialog(
      title: Text(title),
      content: Field('Reason', controller, lines: 3, limit: 2000),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('Cancel'),
        ),
        FilledButton(
          onPressed: () {
            if (controller.text.trim().isNotEmpty) {
              Navigator.pop(context, controller.text.trim());
            }
          },
          child: const Text('Confirm'),
        ),
      ],
    ),
  );
  WidgetsBinding.instance.addPostFrameCallback((_) => controller.dispose());
  return result;
}

Future<bool> confirm(
  BuildContext context,
  String title,
  String description,
  String action,
) async =>
    await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(title),
        content: Text(description),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: Text(action),
          ),
        ],
      ),
    ) ??
    false;

Future<void> download(
  Workspace workspace,
  String path,
  String name,
  String mime, {
  Map<String, String> query = const {},
}) async {
  final bytes = await workspace.call(
    () => workspace.api.bytes(path, query: query),
  );
  await DeviceFiles.save(bytes, name, mime);
}

const decimalKeyboard = TextInputType.numberWithOptions(decimal: true);

/// A shared illustration sheet keeps the web and mobile role artwork consistent.
class AssessmentIllustration extends StatelessWidget {
  const AssessmentIllustration(this.name, {super.key, this.size = 48});
  final String name;
  final double size;

  @override
  Widget build(BuildContext context) {
    final (column, row) = switch (name.toUpperCase()) {
      'MARKER' => (1, 0),
      'MODERATOR' => (2, 0),
      'ROBOT' => (0, 1),
      'PAPER' => (1, 1),
      'VERIFIED' => (2, 1),
      _ => (0, 0),
    };
    return ExcludeSemantics(
      child: SizedBox.square(
        dimension: size,
        child: ClipRect(
          child: Stack(
            children: [
              Positioned(
                left: -column * size,
                top: -row * size,
                width: size * 3,
                height: size * 2,
                child: Image.asset(
                  'assets/assessment-illustrations.webp',
                  fit: BoxFit.fill,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
