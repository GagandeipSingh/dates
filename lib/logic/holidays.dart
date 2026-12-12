// India's gazetted (compulsory) holidays for Central Government offices in
// Delhi/New Delhi, from the Department of Personnel & Training's yearly
// office memorandum (Annexure-I). Offices elsewhere keep 14 of these plus 3
// their state committee picks, so the copy says "India's national list".
//
// 2026: OM F.No. 12/2/2023-JCA of 03.07.2025, with Ambedkar Jayanti added
//       (OM 12/4/2020-JCA of 09.04.2026) and Bakrid moved to 28 May
//       (OM 12/3/2023-JCA of 22.05.2026).
// 2027: OM F.No. 12/2/2023-JCA of 16.07.2026. Ambedkar Jayanti is declared
//       by its own OM each year; none yet for 2027.
//
// A new year's list comes with an app update (the OM is out each July).
// Past the last year here the app shows no holidays rather than guessing.
//
// Native reads this list from the "holiday_list" key for the widget, so the
// app writes it there (Settings.holidays); this file is the one source.

import 'date_math.dart';

class Holiday {
  const Holiday(this.date, this.name, {this.moon = false});

  /// UTC midnight.
  final DateTime date;
  final String name;

  /// Set by the moon (the Eids, Muharram, Milad-un-Nabi): the government
  /// may move it at short notice.
  final bool moon;
}

DateTime _d(int y, int m, int d) => DateTime.utc(y, m, d);

final indiaHolidays = <Holiday>[
  // 2026
  Holiday(_d(2026, 1, 26), 'Republic Day'),
  Holiday(_d(2026, 3, 4), 'Holi'),
  Holiday(_d(2026, 3, 21), 'Eid ul-Fitr', moon: true),
  Holiday(_d(2026, 3, 26), 'Ram Navami'),
  Holiday(_d(2026, 3, 31), 'Mahavir Jayanti'),
  Holiday(_d(2026, 4, 3), 'Good Friday'),
  Holiday(_d(2026, 4, 14), 'Ambedkar Jayanti'),
  Holiday(_d(2026, 5, 1), 'Buddha Purnima'),
  Holiday(_d(2026, 5, 28), 'Bakrid', moon: true),
  Holiday(_d(2026, 6, 26), 'Muharram', moon: true),
  Holiday(_d(2026, 8, 15), 'Independence Day'),
  Holiday(_d(2026, 8, 26), 'Milad-un-Nabi', moon: true),
  Holiday(_d(2026, 9, 4), 'Janmashtami'),
  Holiday(_d(2026, 10, 2), 'Gandhi Jayanti'),
  Holiday(_d(2026, 10, 20), 'Dussehra'),
  Holiday(_d(2026, 11, 8), 'Diwali'),
  Holiday(_d(2026, 11, 24), 'Guru Nanak Jayanti'),
  Holiday(_d(2026, 12, 25), 'Christmas'),
  // 2027
  Holiday(_d(2027, 1, 26), 'Republic Day'),
  Holiday(_d(2027, 3, 10), 'Eid ul-Fitr', moon: true),
  Holiday(_d(2027, 3, 23), 'Holi'),
  Holiday(_d(2027, 3, 26), 'Good Friday'),
  Holiday(_d(2027, 4, 15), 'Ram Navami'),
  Holiday(_d(2027, 4, 19), 'Mahavir Jayanti'),
  Holiday(_d(2027, 5, 17), 'Bakrid', moon: true),
  Holiday(_d(2027, 5, 20), 'Buddha Purnima'),
  Holiday(_d(2027, 6, 16), 'Muharram', moon: true),
  // Two holidays on one Sunday: one entry, both names.
  Holiday(_d(2027, 8, 15), 'Independence Day & Milad-un-Nabi', moon: true),
  Holiday(_d(2027, 8, 25), 'Janmashtami'),
  Holiday(_d(2027, 10, 2), 'Gandhi Jayanti'),
  Holiday(_d(2027, 10, 9), 'Dussehra'),
  Holiday(_d(2027, 10, 29), 'Diwali'),
  Holiday(_d(2027, 11, 14), 'Guru Nanak Jayanti'),
  Holiday(_d(2027, 12, 25), 'Christmas'),
];

/// The last year the list covers.
int get lastHolidayYear => indiaHolidays.last.date.year;

/// Holidays on or after [today], soonest first.
List<Holiday> holidaysFrom(DateTime today) {
  final t = dateOnly(today);
  return [
    for (final h in indiaHolidays)
      if (!h.date.isBefore(t)) h,
  ];
}

/// The next holiday on or after [today], or null past the list's end.
Holiday? nextHoliday(DateTime today) {
  final l = holidaysFrom(today);
  return l.isEmpty ? null : l.first;
}

/// "2026-11-08|Diwali" lines, for the widget (MyDates.kt reads them).
String encodeHolidaysForWidget() => [
  for (final h in indiaHolidays)
    '${h.date.year.toString().padLeft(4, '0')}-'
        '${h.date.month.toString().padLeft(2, '0')}-'
        '${h.date.day.toString().padLeft(2, '0')}|${h.name}',
].join('\n');
