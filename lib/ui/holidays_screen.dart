import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:phosphor_flutter/phosphor_flutter.dart';

import '../logic/date_math.dart';
import '../logic/holidays.dart';
import '../state/today.dart';
import 'kit.dart';
import 'scale.dart';

/// India's national holidays from today, by year: the date on a calendar
/// tile, the name, and how far away it is. Moon-set dates are marked.
class HolidaysScreen extends StatelessWidget {
  const HolidaysScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    final now = TodayScope.now(context);
    final today = dateOnly(now);
    final list = holidaysFrom(today);
    final years = <int, List<Holiday>>{};
    for (final h in list) {
      (years[h.date.year] ??= []).add(h);
    }
    return ToolScreen(
      title: 'Holidays',
      children: [
        if (list.isEmpty)
          Pane(
            child: Text(
              'New dates come with the next app update.',
              style: TextStyle(color: p.sub, fontSize: 15.sp),
            ),
          ),
        for (final e in years.entries) ...[
          SectionTitle('${e.key}'),
          Pane(
            child: Column(
              children: [
                for (final (i, h) in e.value.indexed) ...[
                  if (i > 0) const Hairline(),
                  _HolidayRow(h, h.date.difference(today).inDays),
                ],
              ],
            ),
          ),
        ],
        SizedBox(height: 14.dp),
        Padding(
          padding: EdgeInsets.symmetric(horizontal: 12.dp),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(PhosphorIconsFill.moon, size: 14.dp, color: p.sub),
              SizedBox(width: 6.dp),
              Expanded(
                child: Caption(
                  'Set by the moon, so the date may move. '
                  'Central Government list; your state may add more.',
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _HolidayRow extends StatelessWidget {
  const _HolidayRow(this.h, this.days);
  final Holiday h;
  final int days;

  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    final when = switch (days) {
      0 => 'Today',
      1 => 'Tomorrow',
      _ => 'in ${n(days)} days',
    };
    return Semantics(
      label:
          '${h.name}, ${DateFormat('EEEE d MMMM').format(h.date)}, $when'
          '${h.moon ? ', may move' : ''}',
      excludeSemantics: true,
      child: Row(
        children: [
          // A small calendar leaf: month over day.
          Container(
            width: 44.dp,
            padding: EdgeInsets.symmetric(vertical: 5.dp),
            decoration: BoxDecoration(
              color: p.accent.withValues(alpha: p.dark ? 0.18 : 0.10),
              borderRadius: BorderRadius.circular(12.dp),
            ),
            child: Column(
              children: [
                Text(
                  DateFormat('MMM').format(h.date).toUpperCase(),
                  style: TextStyle(
                    color: p.accent,
                    fontSize: 10.5.sp,
                    fontWeight: FontWeight.w700,
                    letterSpacing: 0.4,
                  ),
                ),
                Text(
                  '${h.date.day}',
                  style: TextStyle(
                    color: p.ink,
                    fontSize: 18.sp,
                    fontWeight: FontWeight.w700,
                    height: 1.15,
                  ),
                ),
              ],
            ),
          ),
          SizedBox(width: 14.dp),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Flexible(
                      child: Text(
                        h.name,
                        style: TextStyle(
                          color: p.ink,
                          fontSize: 16.sp,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                    if (h.moon) ...[
                      SizedBox(width: 6.dp),
                      Icon(PhosphorIconsFill.moon, size: 13.dp, color: p.sub),
                    ],
                  ],
                ),
                Text(
                  DateFormat('EEEE').format(h.date),
                  style: TextStyle(color: p.sub, fontSize: 13.sp),
                ),
              ],
            ),
          ),
          SizedBox(width: 8.dp),
          Text(
            when,
            style: TextStyle(
              color: days == 0 ? p.accent : p.sub,
              fontSize: 14.sp,
              fontWeight: days <= 1 ? FontWeight.w700 : FontWeight.w500,
            ),
          ),
        ],
      ),
    );
  }
}
