import 'package:dates/logic/holidays.dart';
import 'package:dates/logic/my_dates.dart';
import 'package:dates/state/settings.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

SavedDate _d(
  int y,
  int m,
  int d, {
  bool yearly = true,
  String id = 'a',
  String name = 'Mom',
  Remind remind = Remind.off,
}) => SavedDate(
  id: id,
  name: name,
  date: DateTime.utc(y, m, d),
  yearly: yearly,
  remind: remind,
);

void main() {
  final today = DateTime(2026, 12, 12);

  test('JSON round-trips and one damaged row never loses the rest', () {
    final list = [
      _d(1960, 3, 12, remind: Remind.dayBefore),
      _d(2027, 1, 5, yearly: false, id: 'b'),
    ];
    final back = decodeSavedDates(encodeSavedDates(list));
    expect(back.map((s) => s.id), ['a', 'b']);
    expect(back[0].remind, Remind.dayBefore);
    expect(back[1].yearly, isFalse);
    final raw =
        '[{"id":"a","name":"x","y":2026,"m":2,"d":30},'
        '{"id":"b","name":"y","y":2026,"m":2,"d":3,"remind":99},5]';
    final parsed = decodeSavedDates(raw);
    expect(parsed.map((s) => s.id), ['b']);
    expect(parsed.single.remind, Remind.off);
    expect(decodeSavedDates('nope'), isEmpty);
    expect(decodeSavedDates(null), isEmpty);
  });

  test('yearly dates roll over; 29 February falls on the 28th', () {
    final c = countdownTo(_d(2000, 2, 29), today);
    expect(c.when, DateTime.utc(2027, 2, 28));
    expect(c.turns, 27);
    expect(countdownTo(_d(1990, 12, 12), today).days, 0);
    expect(
      countdownTo(_d(1990, 12, 11), today).when,
      DateTime.utc(2027, 12, 11),
    );
  });

  test('labels read like a person would say them', () {
    String l(SavedDate s) => countdownLabel(countdownTo(s, today), today);
    expect(l(_d(2026, 12, 12, yearly: false)), 'Today');
    expect(l(_d(2026, 12, 13, yearly: false)), 'Tomorrow');
    expect(l(_d(2026, 12, 11, yearly: false)), 'Yesterday');
    expect(l(_d(2029, 12, 12, yearly: false)), 'in 1,096 days');
    expect(l(_d(2026, 11, 2, yearly: false)), '40 days ago');
    expect(l(_d(2025, 9, 1, yearly: false)), '1 year 3 months ago');
    expect(l(_d(2024, 12, 12, yearly: false)), '2 years ago');
  });

  test('coming dates first, soonest on top; past ones after, latest first', () {
    final list = [
      _d(2026, 1, 1, yearly: false, id: 'old'),
      _d(1990, 3, 1, id: 'march'),
      _d(2026, 12, 1, yearly: false, id: 'recent'),
      _d(1990, 12, 20, id: 'soon'),
    ];
    expect(sortSavedDates(list, today).map((s) => s.id), [
      'soon',
      'march',
      'recent',
      'old',
    ]);
    expect(nextSavedDate(list, today)!.id, 'soon');
    expect(nextSavedDate([_d(2020, 1, 1, yearly: false)], today), isNull);
  });

  test('holidays: sorted, valid, and the widget lines parse', () {
    for (var i = 1; i < indiaHolidays.length; i++) {
      expect(
        indiaHolidays[i].date.isBefore(indiaHolidays[i - 1].date),
        isFalse,
        reason: indiaHolidays[i].name,
      );
    }
    expect(nextHoliday(today)!.name, 'Christmas');
    expect(nextHoliday(DateTime(2026, 11, 8))!.name, 'Diwali');
    expect(nextHoliday(DateTime(2028, 1, 1)), isNull);
    for (final line in encodeHolidaysForWidget().split('\n')) {
      expect(line, matches(RegExp(r'^\d{4}-\d{2}-\d{2}\|.+$')));
    }
  });

  testWidgets('the store saves, edits and deletes', (t) async {
    SharedPreferences.setMockInitialValues({'holidays': false});
    late Settings s;
    await t.runAsync(() async => s = await Settings.load());
    s.saveDate(_d(1990, 3, 1));
    s.saveDate(_d(1990, 3, 1, name: 'Mum'));
    expect(s.myDates.single.name, 'Mum');
    s.saveDate(_d(2027, 1, 5, yearly: false, id: 'b'));
    s.deleteDate('a');
    expect(s.myDates.map((d) => d.id), ['b']);
    // Written where native reads it.
    final prefs = await SharedPreferences.getInstance();
    expect(decodeSavedDates(prefs.getString('my_dates')).single.id, 'b');
    expect(s.holidays, isFalse);
    s.holidays = true;
    expect(prefs.getString('holiday_list'), encodeHolidaysForWidget());
    await t.pumpWidget(const SizedBox());
  });
}
