import 'package:bangla_assessment/api.dart';
import 'package:bangla_assessment/setup.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('upload serializes header, region and confirmation together', () {
    expect(Map.fromEntries(identityFields('10', '2,0,0,10,20', true)), {
      'maskHeaderPercent': '10',
      'maskRegions': '2,0,0,10,20',
      'maskConfirmed': 'true',
    });
    expect(() => identityFields('51', '', true), throwsA(isA<ApiError>()));
    expect(
      () => identityFields('0', '1,0,0,20,10', false),
      throwsA(isA<ApiError>()),
    );
  });
}
