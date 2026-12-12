// "My dates": dates the user saves (a birthday, a trip, the day a job
// started) and how far away each one is. Pure Dart, so every rule is tested.
//
// The list is stored as JSON under the "my_dates" key, and native reads the
// same JSON for the "Coming up" widget and the reminders (MyDates.kt): the
// field names here are a contract with that file.

import 'dart:convert';

import 'date_math.dart';

/// When a reminder fires, in days before the date. [Remind.off] is none.
enum Remind {
  off(-1, 'Off'),
  onTheDay(0, 'On the day'),
  dayBefore(1, '1 day before'),
  weekBefore(7, '1 week before');

  const Remind(this.days, this.label);
  final int days;
  final String label;

  static Remind of(Object? days) =>
      Remind.values.firstWhere((r) => r.days == days, orElse: () => Remind.off);
}

class SavedDate {
  const SavedDate({
    required this.id,
    required this.name,
    required this.date,
    required this.yearly,
    this.remind = Remind.off,
  });

  final String id;
  final String name;

  /// The calendar day only (UTC midnight).
  final DateTime date;

  /// Comes round every year (a birthday, an anniversary).
  final bool yearly;

  final Remind remind;

  SavedDate copyWith({
    String? name,
    DateTime? date,
    bool? yearly,
    Remind? remind,
  }) => SavedDate(
    id: id,
    name: name ?? this.name,
    date: date == null ? this.date : dateOnly(date),
    yearly: yearly ?? this.yearly,
    remind: remind ?? this.remind,
  );

  Map<String, Object> toJson() => {
    'id': id,
    'name': name,
    'y': date.year,
    'm': date.month,
    'd': date.day,
    'yearly': yearly,
    'remind': remind.days,
  };

  /// Null for a damaged entry, so one bad row never loses the rest.
  static SavedDate? fromJson(Object? j) {
    if (j is! Map) return null;
    final id = j['id'], name = j['name'];
    final y = j['y'], m = j['m'], d = j['d'];
    if (id is! String || name is! String) return null;
    if (y is! int || m is! int || d is! int) return null;
    if (m < 1 || m > 12 || d < 1 || d > daysInMonth(y, m)) return null;
    return SavedDate(
      id: id,
      name: name,
      date: DateTime.utc(y, m, d),
      yearly: j['yearly'] == true,
      remind: Remind.of(j['remind']),
    );
  }
}

/// The most dates kept. A list past this is a chore, not a glance.
const maxSavedDates = 50;

/// The longest name kept.
const maxSavedDateName = 40;

String encodeSavedDates(List<SavedDate> list) =>
    jsonEncode([for (final s in list) s.toJson()]);

List<SavedDate> decodeSavedDates(String? raw) {
  if (raw == null || raw.isEmpty) return [];
  try {
    final j = jsonDecode(raw);
    if (j is! List) return [];
    return [for (final e in j) ?SavedDate.fromJson(e)];
  } on FormatException {
    return [];
  }
}

/// Where a saved date stands from [today].
class Countdown {
  const Countdown({required this.when, required this.days, this.turns});

  /// The occurrence counted to: the next one for a yearly date.
  final DateTime when;

  /// Days from today: 0 today, negative once passed.
  final int days;

  /// Years it completes on [when] (a yearly date from a past year), or null.
  final int? turns;
}

Countdown countdownTo(SavedDate s, DateTime today) {
  final t = dateOnly(today);
  if (!s.yearly) {
    return Countdown(when: s.date, days: s.date.difference(t).inDays);
  }
  // Yearly: the next time it comes round, today included. 29 Feb is kept
  // on 28 Feb in a common year (birthdayIn).
  final next = nextBirthday(s.date, t);
  return Countdown(
    when: next.date,
    days: next.daysAway,
    turns: next.turning > 0 ? next.turning : null,
  );
}

/// "Today", "Tomorrow", "in 12 days", "Yesterday", "40 days ago", and for a
/// date long gone "1 year 3 months ago".
String countdownLabel(Countdown c, DateTime today) {
  final d = c.days;
  if (d == 0) return 'Today';
  if (d == 1) return 'Tomorrow';
  if (d == -1) return 'Yesterday';
  if (d > 0) return 'in ${_n(d)} days';
  if (d > -60) return '${_n(-d)} days ago';
  final s = spanBetween(c.when, dateOnly(today), ignoreTime: true);
  String unit(int v, String w) => '$v $w${v == 1 ? '' : 's'}';
  final parts = [
    if (s.years > 0) unit(s.years, 'year'),
    if (s.months > 0) unit(s.months, 'month'),
  ];
  return '${parts.isEmpty ? unit(s.days, 'day') : parts.join(' ')} ago';
}

/// Coming dates first, soonest at the top; then past ones, latest first.
List<SavedDate> sortSavedDates(List<SavedDate> list, DateTime today) {
  final days = {for (final s in list) s.id: countdownTo(s, today).days};
  return [...list]..sort((a, b) {
    final x = days[a.id]!, y = days[b.id]!;
    if ((x >= 0) != (y >= 0)) return x >= 0 ? -1 : 1;
    final c = x >= 0 ? x.compareTo(y) : y.compareTo(x);
    return c != 0 ? c : a.name.toLowerCase().compareTo(b.name.toLowerCase());
  });
}

/// The saved date coming soonest (today included), or null.
SavedDate? nextSavedDate(List<SavedDate> list, DateTime today) {
  final coming = sortSavedDates(list, today);
  return coming.isNotEmpty && countdownTo(coming.first, today).days >= 0
      ? coming.first
      : null;
}

/// Thousands grouped, as the rest of the app prints counts.
String _n(int v) =>
    v.toString().replaceAllMapped(RegExp(r'\B(?=(\d{3})+(?!\d))'), (_) => ',');
