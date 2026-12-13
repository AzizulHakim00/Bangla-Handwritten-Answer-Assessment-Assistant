import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:math';
import 'dart:typed_data';

typedef Data = Map<String, dynamic>;

Data data(Object? value) =>
    value is Map ? Map<String, dynamic>.from(value) : {};
List<Data> rows(Object? value) =>
    value is List ? value.whereType<Map>().map(data).toList() : [];
String str(Object? value) => value?.toString() ?? '';
int integer(Object? value, [int fallback = 0]) =>
    int.tryParse(str(value)) ?? fallback;

const localServer = 'http://127.0.0.1:8085';
const defaultServer = String.fromEnvironment(
  'ASSESSMENT_BASE_URL',
  defaultValue: localServer,
);

bool isLocalServer(Uri server) =>
    {'127.0.0.1', 'localhost', '10.0.2.2'}.contains(server.host);

Uri validateServer(String input) {
  final uri = Uri.tryParse(input.trim());
  if (uri == null ||
      !uri.hasAuthority ||
      uri.host.isEmpty ||
      uri.userInfo.isNotEmpty ||
      uri.authority.contains('@') ||
      uri.hasQuery ||
      uri.hasFragment ||
      (uri.path.isNotEmpty && uri.path != '/') ||
      (uri.scheme != 'https' &&
          !(uri.scheme == 'http' && isLocalServer(uri)))) {
    throw const ApiError(
      0,
      'Enter an HTTPS server address or the local demo address.',
    );
  }
  return uri.replace(path: '');
}

class ApiError implements Exception {
  const ApiError(this.status, this.message);
  final int status;
  final String message;
  @override
  String toString() => message;
}

class LocalFile {
  const LocalFile(this.path, this.name, this.size);
  factory LocalFile.fromMap(Map<Object?, Object?> map) =>
      LocalFile(str(map['path']), str(map['name']), integer(map['size']));
  final String path;
  final String name;
  final int size;
}

class _Reply {
  const _Reply(this.status, this.body, [this.redirect]);
  final int status;
  final Uint8List body;
  final String? redirect;
  Object? get json => jsonDecode(utf8.decode(body));
}

String requestKey() {
  final random = Random.secure();
  return List.generate(
    16,
    (_) => random.nextInt(256).toRadixString(16).padLeft(2, '0'),
  ).join();
}

class AssessmentApi {
  AssessmentApi(String server)
    : origin = validateServer(server),
      _client = HttpClient()..connectionTimeout = const Duration(seconds: 10);
  final Uri origin;
  final HttpClient _client;
  Cookie? _session;
  bool _closed = false;
  static const _timeout = Duration(seconds: 35);

  void close() {
    _closed = true;
    _session = null;
    _client.close(force: true);
  }

  Future<_Reply> _send(
    String method,
    String path, {
    Map<String, String> query = const {},
    Map<String, String> headers = const {},
    Future<void> Function(HttpClientRequest)? write,
    Duration timeout = _timeout,
  }) async {
    try {
      if (_closed) {
        throw const ApiError(401, 'Your session ended. Sign in again.');
      }
      final uri = origin.replace(
        path: path,
        queryParameters: query.isEmpty ? null : query,
      );
      final request = await _client.openUrl(method, uri).timeout(_timeout);
      request.followRedirects = false;
      request.headers.set(HttpHeaders.cacheControlHeader, 'no-store');
      for (final entry in headers.entries) {
        request.headers.set(entry.key, entry.value);
      }
      final cookie = _session;
      if (cookie != null && (!cookie.secure || uri.scheme == 'https')) {
        request.cookies.add(Cookie(cookie.name, cookie.value));
      }
      if (write != null) await write(request).timeout(timeout);
      final response = await request.close().timeout(timeout);
      for (final incoming in response.cookies) {
        if (incoming.name == 'JSESSIONID') {
          _session =
              incoming.value.isEmpty ||
                  (incoming.maxAge != null && incoming.maxAge! <= 0)
              ? null
              : incoming;
        }
      }
      final output = BytesBuilder(copy: false);
      await for (final chunk in response.timeout(timeout)) {
        if (output.length + chunk.length > 64 * 1024 * 1024) {
          request.abort();
          throw const ApiError(
            413,
            'The response is too large to open on this device.',
          );
        }
        output.add(chunk);
      }
      return _Reply(
        response.statusCode,
        output.takeBytes(),
        response.headers.value('location'),
      );
    } on TimeoutException {
      throw const ApiError(
        0,
        'The server took too long to respond. Refresh before retrying.',
      );
    } on TlsException {
      throw const ApiError(0, 'The server certificate could not be verified.');
    } on IOException {
      throw const ApiError(
        0,
        'Could not connect to the assessment server. Check the address and connection.',
      );
    }
  }

  _Reply _check(_Reply reply) {
    if (reply.status >= 200 && reply.status < 300) return reply;
    if (reply.status == 401 || reply.status == 302) {
      throw const ApiError(401, 'Your session expired. Sign in again.');
    }
    String message = '';
    try {
      final payload = data(reply.json);
      message = str(payload['message'] ?? payload['detail']);
    } on FormatException {
      // A proxy or a login endpoint can return HTML.
    }
    if (message.isEmpty) {
      message = switch (reply.status) {
        403 => 'Access denied. Check your account permissions and refresh.',
        409 => 'This record changed. Refresh it and check your draft before retrying.',
        429 => 'Too many attempts. Wait a moment before retrying.',
        _ => 'Server request failed (HTTP ${reply.status}).',
      };
    }
    throw ApiError(reply.status, message);
  }

  String? _demoDomain(String markup) {
    if (!markup.contains('name="local-demo-enabled" content="true"')) {
      return null;
    }
    return markup.contains('name="isolated-demo-workspace" content="true"')
        ? 'demo.local'
        : 'school.local';
  }

  Future<String?> demoDomain() async {
    final login = _check(await _send('GET', '/login'));
    return _demoDomain(utf8.decode(login.body));
  }

  Future<Data> signIn({
    String email = '',
    String password = '',
    String otp = '',
    String? demoRole,
  }) async {
    final login = _check(await _send('GET', '/login'));
    final markup = utf8.decode(login.body);
    final token = RegExp(r'<meta\s+name="csrf-token"\s+content="([^"]+)"')
        .firstMatch(markup)
        ?.group(1);
    if (token == null) {
      throw const ApiError(
        0,
        'This address did not return the assessment sign-in page.',
      );
    }
    if (demoRole != null && _demoDomain(markup) == null) {
      throw const ApiError(
        0,
        'Demo sign-in is disabled for this server address.',
      );
    }
    final form = Uri(
      queryParameters: {
        '_csrf': token,
        if (demoRole != null)
          'demoRole': demoRole
        else
          'username': email.trim(),
        if (demoRole == null) 'password': password,
        if (otp.trim().isNotEmpty) 'otp': otp.trim(),
      },
    ).query;
    final result = await _send(
      'POST',
      '/login',
      headers: {
        HttpHeaders.contentTypeHeader: 'application/x-www-form-urlencoded',
      },
      write: (request) async => request.write(form),
    );
    if (result.status == 302 || result.status == 303) {
      if (result.redirect?.contains('/login?error') ?? true) {
        throw const ApiError(
          401,
          'Sign-in failed. Check your email, password and authenticator code if assigned.',
        );
      }
    } else {
      _check(result);
    }
    return workspace();
  }

  Future<Map<String, String>> _csrf() async {
    final token = await get('/api/csrf');
    final name = str(token['headerName']);
    final value = str(token['token']);
    if (name.isEmpty || value.isEmpty) {
      throw const ApiError(
        0,
        'The server did not provide a security token. Sign in again.',
      );
    }
    return {name: value};
  }

  Future<void> signOut() async {
    try {
      final response = await _send('POST', '/logout', headers: await _csrf());
      if (response.status != 302 && response.status != 303) _check(response);
    } finally {
      close();
    }
  }

  Future<Data> workspace() => get('/api/workspace');

  Future<Data> get(String path, {Map<String, String> query = const {}}) async =>
      data(_check(await _send('GET', path, query: query)).json);

  Future<List<Data>> list(
    String path, {
    Map<String, String> query = const {},
  }) async => rows(_check(await _send('GET', path, query: query)).json);

  Future<Uint8List> bytes(
    String path, {
    Map<String, String> query = const {},
  }) async => _check(await _send('GET', path, query: query)).body;

  Future<Data> post(String path, Data body, {String? idempotencyKey}) async =>
      data(
        _check(
          await _send(
            'POST',
            path,
            headers: {
              ...await _csrf(),
              HttpHeaders.contentTypeHeader: 'application/json; charset=utf-8',
              HttpHeaders.acceptHeader: 'application/json',
              'Idempotency-Key': ?idempotencyKey,
            },
            write: (request) async => request.write(jsonEncode(body)),
          ),
        ).json,
      );

  Future<Data> multipart(
    String path,
    List<MapEntry<String, String>> fields,
    String fieldName,
    List<LocalFile> files,
  ) async {
    const limit = 20 * 1024 * 1024;
    for (final file in files) {
      if (file.size <= 0 || file.size > limit) {
        throw const ApiError(
          413,
          'Use documents between 1 byte and 20 MB each.',
        );
      }
    }
    final boundary = 'assessment-${requestKey()}';
    final reply = await _send(
      'POST',
      path,
      timeout: const Duration(minutes: 4),
      headers: {
        ...await _csrf(),
        HttpHeaders.contentTypeHeader:
            'multipart/form-data; boundary=$boundary',
        HttpHeaders.acceptHeader: 'application/json',
      },
      write: (request) async {
        for (final field in fields) {
          request.write(
            '--$boundary\r\nContent-Disposition: form-data; name="${field.key}"\r\n\r\n${field.value}\r\n',
          );
        }
        for (final selected in files) {
          final name = selected.name.replaceAll(RegExp(r'["\\\r\n]'), '_');
          request.write(
            '--$boundary\r\nContent-Disposition: form-data; name="$fieldName"; filename="$name"\r\nContent-Type: application/octet-stream\r\n\r\n',
          );
          await request.addStream(File(selected.path).openRead());
          request.write('\r\n');
        }
        request.write('--$boundary--\r\n');
      },
    );
    return data(_check(reply).json);
  }
}
