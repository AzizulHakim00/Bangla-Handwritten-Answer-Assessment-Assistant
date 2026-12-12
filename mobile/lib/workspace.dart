import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import 'api.dart';

export 'domain.dart';

class Workspace extends ChangeNotifier {
  Workspace(this.api, this.snapshot, this.sessionEnded);

  final AssessmentApi api;
  final VoidCallback sessionEnded;
  Data snapshot;
  bool _ended = false;
  bool _disposed = false;

  String get role => str(snapshot['role']);
  String get email => str(snapshot['user']);
  bool get teacher => role == 'TEACHER';
  bool get marker => role == 'MARKER';
  bool get moderator => role == 'MODERATOR';
  bool get reports => teacher || moderator;
  int get version => integer(snapshot['version']);
  List<Data> get exams => rows(snapshot['exams']);
  List<Data> get scripts => rows(snapshot['scripts']);
  Data exam(String id) =>
      exams.firstWhere((row) => row['id'] == id, orElse: () => {});
  Data script(String id) =>
      scripts.firstWhere((row) => row['id'] == id, orElse: () => {});
  String examName(Object? id) {
    final name = str(exam(str(id))['name']);
    return name.isEmpty ? str(id) : name;
  }

  Future<T> call<T>(Future<T> Function() action) async {
    try {
      return await action();
    } on ApiError catch (error) {
      if (error.status == 401 && !_ended && !_disposed) {
        _ended = true;
        api.close();
        sessionEnded();
      }
      rethrow;
    }
  }

  Future<void> refresh() async {
    final next = await call(api.workspace);
    if (_disposed || integer(next['version']) < version) return;
    snapshot = next;
    notifyListeners();
  }

  Future<Data> change(String path, Data fields, {int? expected}) async {
    final result = await call(
      () => api.post(path, {...fields, 'version': expected ?? version}),
    );
    final nextVersion = integer(result['version'], -1);
    if (!_disposed &&
        nextVersion >= version &&
        result['exams'] is List &&
        result['scripts'] is List) {
      snapshot = {
        ...snapshot,
        'version': nextVersion,
        'exams': result['exams'],
        'scripts': result['scripts'],
      };
      notifyListeners();
    }
    return result;
  }

  Future<void> signOut() async {
    try {
      await api.signOut();
    } finally {
      if (!_ended && !_disposed) {
        _ended = true;
        sessionEnded();
      }
    }
  }

  @override
  void dispose() {
    _disposed = true;
    api.close();
    super.dispose();
  }
}

class DeviceFiles {
  static const _channel = MethodChannel('bangla_assessment/files');
  static Future<List<LocalFile>> pick({
    bool multiple = false,
    bool zip = false,
  }) async {
    final files = await _channel.invokeListMethod<Map<Object?, Object?>>(
      'pick',
      {'multiple': multiple, 'zip': zip},
    );
    return files?.map(LocalFile.fromMap).toList() ?? [];
  }

  static Future<LocalFile?> photo() async {
    final file = await _channel.invokeMapMethod<Object?, Object?>('photo');
    return file == null ? null : LocalFile.fromMap(file);
  }

  static Future<bool> save(Uint8List bytes, String name, String mime) async {
    // Pass a cache-file path so a large report does not cross the platform channel.
    final location = await _channel.invokeMethod<String>('exportDirectory');
    if (location == null) {
      throw const ApiError(0, 'The device could not prepare export storage.');
    }
    final temporary = await Directory(location).createTemp('export-');
    try {
      final file = await File('${temporary.path}/export').writeAsBytes(bytes);
      return await _channel.invokeMethod<bool>('save', {
            'path': file.path,
            'name': name,
            'mime': mime,
          }) ??
          false;
    } finally {
      await temporary.delete(recursive: true);
    }
  }

  static void discard(LocalFile file) {
    File(file.path).delete().ignore();
  }
}
