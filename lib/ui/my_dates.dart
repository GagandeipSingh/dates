import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:intl/intl.dart';
import 'package:phosphor_flutter/phosphor_flutter.dart';

import '../logic/holidays.dart';
import '../logic/my_dates.dart';
import '../state/reminders.dart';
import '../state/settings.dart';
import 'glass_surface.dart';
import 'kit.dart';
import 'page_motion.dart';
import 'scale.dart';

/// The colours the Today tab uses for a saved date's tile.
const kYearlyColour = Color(0xFFE5407F);
const kOnceColour = Color(0xFF14A37F);

IconData savedDateIcon(SavedDate s) =>
    s.yearly ? PhosphorIconsFill.cake : PhosphorIconsFill.flag;

Color savedDateColour(SavedDate s) => s.yearly ? kYearlyColour : kOnceColour;

/// A colour for things the user did not save (holidays, New Year).
const kHolidayColour = Color(0xFF1E7BF2);
const kNewYearColour = Color(0xFF6A4CF5);

/// How many rows Coming up shows before "All dates" takes over.
const _maxRows = 5;

/// One row of Coming up: what, when, and how far away.
class _Event {
  const _Event({
    required this.icon,
    required this.colour,
    required this.title,
    required this.when,
    required this.days,
    this.remind = false,
    this.saved = false,
    this.onTap,
  });
  final IconData icon;
  final Color colour;
  final String title, when;
  final int days;
  final bool remind, saved;
  final VoidCallback? onTap;
}

_Event _savedEvent(BuildContext context, SavedDate d, DateTime now) {
  final c = countdownTo(d, now);
  final when = DateFormat('EEE, d MMM').format(c.when);
  return _Event(
    icon: savedDateIcon(d),
    colour: savedDateColour(d),
    title: d.name,
    when: [
      if (c.when.year != now.year)
        DateFormat('EEE, d MMM y').format(c.when)
      else
        when,
      if (d.yearly && c.turns != null && c.turns! > 0) 'turns ${c.turns}',
    ].join(' · '),
    days: c.days,
    remind: d.remind != Remind.off,
    saved: true,
    onTap: () => showDateEditor(context, existing: d),
  );
}

/// "Coming up" on the Today tab: the user's own dates, the next holiday and
/// New Year in one list, soonest first. A saved date is never shown twice,
/// and past one-off dates wait in All dates.
class ComingUpSection extends StatelessWidget {
  const ComingUpSection({super.key, required this.now, this.onHolidays});
  final DateTime now;

  /// Opens the holiday list; the holiday row is plain without it.
  final VoidCallback? onHolidays;

  @override
  Widget build(BuildContext context) {
    final s = SettingsScope.of(context);
    final today = DateTime(now.year, now.month, now.day);
    final saved = sortSavedDates(s.myDates, today);
    final coming = [
      for (final d in saved)
        if (countdownTo(d, today).days >= 0) d,
    ];
    int until(DateTime d) => DateTime.utc(
      d.year,
      d.month,
      d.day,
    ).difference(DateTime.utc(today.year, today.month, today.day)).inDays;
    final holiday = s.holidays ? nextHoliday(today) : null;
    final newYear = DateTime(today.year + 1, 1, 1);
    final fmt = DateFormat('EEE, d MMM');
    final events = <_Event>[
      for (final d in coming) _savedEvent(context, d, today),
      if (holiday != null)
        _Event(
          icon: PhosphorIconsFill.flag,
          colour: kHolidayColour,
          title: holiday.name,
          when: fmt.format(holiday.date),
          days: until(holiday.date),
          onTap: onHolidays,
        ),
      _Event(
        icon: PhosphorIconsFill.confetti,
        colour: kNewYearColour,
        title: 'New Year',
        when: DateFormat('EEE, d MMM y').format(newYear),
        days: until(newYear),
      ),
    ]..sort((a, b) => a.days.compareTo(b.days));
    // Saved dates the list leaves out (past, or past the row limit) are
    // one tap away in All dates.
    final shown = events.take(_maxRows).toList();
    final hidden = saved.length - shown.where((e) => e.saved).length;
    final p = Pal.of(context);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: EdgeInsets.fromLTRB(12.dp, 14.dp, 0, 0),
          child: Row(
            children: [
              Expanded(
                child: Semantics(
                  header: true,
                  child: const Caption('Coming up'),
                ),
              ),
              if (saved.isNotEmpty && saved.length < maxSavedDates)
                _HeaderButton(
                  label: 'Add',
                  icon: PhosphorIconsBold.plus,
                  onTap: () => showDateEditor(context),
                ),
            ],
          ),
        ),
        SizedBox(height: saved.isEmpty ? 8.dp : 2.dp),
        Pane(
          padding: EdgeInsets.symmetric(vertical: 6.dp),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final e in shown) _EventRow(event: e),
              if (saved.isEmpty)
                _PromptRow(
                  icon: PhosphorIconsBold.plus,
                  colour: p.accentRaw,
                  title: 'Add a date',
                  sub: 'Birthdays, trips, anything',
                  onTap: () => showDateEditor(context),
                )
              else if (hidden > 0)
                _PromptRow(
                  icon: PhosphorIconsFill.listBullets,
                  colour: p.sub,
                  title: 'All dates',
                  sub: '${saved.length} saved',
                  onTap: () => Navigator.of(
                    context,
                  ).push(AppPageRoute(builder: (_) => const AllDatesScreen())),
                ),
            ],
          ),
        ),
      ],
    );
  }
}

/// Every saved date, past ones included, to change or delete.
class AllDatesScreen extends StatelessWidget {
  const AllDatesScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final s = SettingsScope.of(context);
    final now = DateTime.now();
    final today = DateTime(now.year, now.month, now.day);
    final list = sortSavedDates(s.myDates, today);
    return ToolScreen(
      title: 'My dates',
      children: [
        Pane(
          padding: EdgeInsets.symmetric(vertical: 6.dp),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final d in list)
                _EventRow(event: _savedEvent(context, d, today)),
              if (list.length < maxSavedDates)
                _PromptRow(
                  icon: PhosphorIconsBold.plus,
                  colour: Pal.of(context).accentRaw,
                  title: 'Add a date',
                  onTap: () => showDateEditor(context),
                ),
            ],
          ),
        ),
      ],
    );
  }
}

class _HeaderButton extends StatelessWidget {
  const _HeaderButton({
    required this.label,
    required this.icon,
    required this.onTap,
  });
  final String label;
  final IconData icon;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    return Semantics(
      button: true,
      label: 'Add a date',
      excludeSemantics: true,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onTap,
        child: ConstrainedBox(
          constraints: BoxConstraints(minHeight: 48.dp, minWidth: 48.dp),
          child: Padding(
            padding: EdgeInsets.symmetric(horizontal: 12.dp),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(icon, size: 15.dp, color: p.accent),
                SizedBox(width: 5.dp),
                Text(
                  label,
                  style: TextStyle(
                    color: p.accent,
                    fontSize: 14.5.sp,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// A row inside a card: highlights under the finger, no card of its own.
class _RowPress extends StatefulWidget {
  const _RowPress({required this.label, required this.child, this.onTap});
  final String label;
  final Widget child;
  final VoidCallback? onTap;

  @override
  State<_RowPress> createState() => _RowPressState();
}

class _RowPressState extends State<_RowPress> {
  bool down = false;

  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    final body = AnimatedContainer(
      duration: const Duration(milliseconds: 120),
      margin: EdgeInsets.symmetric(horizontal: 6.dp),
      padding: EdgeInsets.fromLTRB(10.dp, 11.dp, 12.dp, 11.dp),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(18.dp),
        color: down ? p.faint : Colors.transparent,
      ),
      child: widget.child,
    );
    final tap = widget.onTap;
    if (tap == null) {
      return Semantics(
        label: widget.label,
        excludeSemantics: true,
        child: body,
      );
    }
    return Semantics(
      button: true,
      label: widget.label,
      excludeSemantics: true,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTapDown: (_) => setState(() => down = true),
        onTapCancel: () => setState(() => down = false),
        onTapUp: (_) => setState(() => down = false),
        onTap: () {
          HapticFeedback.lightImpact();
          tap();
        },
        child: body,
      ),
    );
  }
}

class _EventRow extends StatelessWidget {
  const _EventRow({required this.event});
  final _Event event;

  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    final e = event;
    final d = e.days;
    // The figure carries the row: a big number, its unit small under it.
    final (figure, unit) = d == 0
        ? ('Today', null)
        : d == 1
        ? ('1', 'day')
        : d > 0
        ? (_n(d), 'days')
        : (_n(-d), d == -1 ? 'day ago' : 'days ago');
    final soon = d >= 0 && d <= 1;
    return _RowPress(
      label: '${e.title}, ${e.when}, ${d == 0 ? 'today' : '$figure $unit'}',
      onTap: e.onTap,
      child: Row(
        children: [
          _Tile(e.icon, e.colour),
          SizedBox(width: 12.dp),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  e.title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: p.ink,
                    fontSize: 15.5.sp,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                SizedBox(height: 2.dp),
                Row(
                  children: [
                    if (e.remind) ...[
                      Icon(PhosphorIconsFill.bell, size: 12.dp, color: p.sub),
                      SizedBox(width: 4.dp),
                    ],
                    Flexible(
                      child: Text(
                        e.when,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(color: p.sub, fontSize: 13.sp),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
          SizedBox(width: 10.dp),
          Column(
            crossAxisAlignment: CrossAxisAlignment.end,
            mainAxisSize: MainAxisSize.min,
            children: [
              CountText(
                figure,
                style: TextStyle(
                  color: soon ? p.accent : (d < 0 ? p.sub : p.ink),
                  fontSize: unit == null ? 15.sp : 18.sp,
                  fontWeight: FontWeight.w700,
                  height: 1.1,
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
              if (unit != null)
                Text(
                  unit,
                  style: TextStyle(color: p.sub, fontSize: 11.5.sp),
                ),
            ],
          ),
        ],
      ),
    );
  }
}

class _PromptRow extends StatelessWidget {
  const _PromptRow({
    required this.icon,
    required this.colour,
    required this.title,
    required this.onTap,
    this.sub,
  });
  final IconData icon;
  final Color colour;
  final String title;
  final String? sub;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    return _RowPress(
      label: title,
      onTap: onTap,
      child: Row(
        children: [
          _Tile(icon, colour),
          SizedBox(width: 12.dp),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: TextStyle(
                    color: p.ink,
                    fontSize: 15.5.sp,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                if (sub != null)
                  Text(
                    sub!,
                    style: TextStyle(color: p.sub, fontSize: 13.sp),
                  ),
              ],
            ),
          ),
          Icon(PhosphorIconsBold.caretRight, size: 15.dp, color: p.sub),
        ],
      ),
    );
  }
}

class _Tile extends StatelessWidget {
  const _Tile(this.icon, this.colour);
  final IconData icon;
  final Color colour;
  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    return Container(
      width: 36.dp,
      height: 36.dp,
      decoration: BoxDecoration(
        color: colour.withValues(alpha: p.dark ? 0.2 : 0.13),
        borderRadius: BorderRadius.circular(11.dp),
      ),
      alignment: Alignment.center,
      child: Icon(icon, size: 19.dp, color: colour),
    );
  }
}

String _n(int v) => NumberFormat.decimalPattern().format(v);

/// Adds a date, or changes or deletes [existing].
Future<void> showDateEditor(BuildContext context, {SavedDate? existing}) =>
    showAppSheet<void>(
      context,
      builder: (_) => _DateEditor(existing: existing),
    );

class _DateEditor extends StatefulWidget {
  const _DateEditor({this.existing});
  final SavedDate? existing;

  @override
  State<_DateEditor> createState() => _DateEditorState();
}

class _DateEditorState extends State<_DateEditor> {
  late final TextEditingController _name = TextEditingController(
    text: widget.existing?.name ?? '',
  );
  late DateTime _date = widget.existing?.date ?? _today();
  late bool _yearly = widget.existing?.yearly ?? true;
  late Remind _remind = widget.existing?.remind ?? Remind.off;

  /// Why the reminder could not be turned on, shown under it.
  NotifyAnswer? _notifyProblem;

  static DateTime _today() {
    final n = DateTime.now();
    return DateTime.utc(n.year, n.month, n.day);
  }

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  bool get _canSave => _name.text.trim().isNotEmpty;

  Future<void> _pickDate() async {
    final d = await showGlassDatePicker(
      context: context,
      title: 'Date',
      initialDateTime: DateTime(_date.year, _date.month, _date.day),
      minimumDate: DateTime(1900),
      maximumDate: DateTime(2200, 12, 31),
    );
    if (d != null && mounted) {
      setState(() => _date = DateTime.utc(d.year, d.month, d.day));
    }
  }

  /// Turning a reminder on is the one moment the app asks for
  /// notifications: never at start, never for anything else.
  Future<void> _setRemind(Remind r) async {
    setState(() {
      _remind = r;
      _notifyProblem = null;
    });
    if (r == Remind.off || !remindersSupported) return;
    final answer = await askToNotify();
    if (!mounted || answer == NotifyAnswer.allowed) return;
    setState(() {
      _remind = Remind.off;
      _notifyProblem = answer;
    });
  }

  void _save() {
    if (!_canSave) return;
    final s = SettingsScope.of(context);
    final name = _name.text.trim();
    final saved =
        widget.existing?.copyWith(
          name: name,
          date: _date,
          yearly: _yearly,
          remind: _remind,
        ) ??
        SavedDate(
          id: DateTime.now().microsecondsSinceEpoch.toRadixString(36),
          name: name,
          date: _date,
          yearly: _yearly,
          remind: _remind,
        );
    s.saveDate(saved);
    Navigator.of(context).pop();
  }

  void _delete() {
    SettingsScope.of(context).deleteDate(widget.existing!.id);
    Navigator.of(context).pop();
    showToast(context, message: 'Deleted', icon: PhosphorIconsBold.trash);
  }

  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    final editing = widget.existing != null;
    final field = OutlineInputBorder(
      borderRadius: BorderRadius.circular(14.dp),
      borderSide: BorderSide.none,
    );
    return Padding(
      padding: EdgeInsets.fromLTRB(20.dp, 12.dp, 20.dp, 12.dp),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            editing ? 'Edit date' : 'New date',
            style: TextStyle(
              color: p.ink,
              fontSize: 17.sp,
              fontWeight: FontWeight.w600,
            ),
          ),
          SizedBox(height: 14.dp),
          TextField(
            controller: _name,
            autofocus: !editing,
            onChanged: (_) => setState(() {}),
            onSubmitted: (_) => _save(),
            textCapitalization: TextCapitalization.sentences,
            textInputAction: TextInputAction.done,
            inputFormatters: [
              LengthLimitingTextInputFormatter(maxSavedDateName),
            ],
            style: TextStyle(color: p.ink, fontSize: 17.sp),
            cursorColor: p.accent,
            decoration: InputDecoration(
              hintText: "Name, like Mom's birthday",
              hintStyle: TextStyle(color: p.sub.withValues(alpha: 0.6)),
              filled: true,
              fillColor: p.faint,
              contentPadding: EdgeInsets.symmetric(
                horizontal: 16.dp,
                vertical: 14.dp,
              ),
              border: field,
              enabledBorder: field,
              focusedBorder: field.copyWith(
                borderSide: BorderSide(color: p.accent, width: 1.5),
              ),
            ),
          ),
          SizedBox(height: 12.dp),
          GlassPress(
            label: 'Date, ${DateFormat('EEEE d MMMM y').format(_date)}',
            onTap: _pickDate,
            builder: (down) => Container(
              constraints: BoxConstraints(minHeight: 52.dp),
              padding: EdgeInsets.symmetric(horizontal: 16.dp),
              decoration: BoxDecoration(
                color: down ? p.faint.withValues(alpha: 0.9) : p.faint,
                borderRadius: BorderRadius.circular(14.dp),
              ),
              child: Row(
                children: [
                  Text(
                    'Date',
                    style: TextStyle(color: p.ink, fontSize: 17.sp),
                  ),
                  const Spacer(),
                  Text(
                    DateFormat('EEE, d MMM y').format(_date),
                    style: TextStyle(
                      color: p.accent,
                      fontSize: 16.sp,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
          ),
          SizedBox(height: 8.dp),
          SwitchRow(
            label: 'Every year',
            hint: 'For birthdays and anniversaries',
            value: _yearly,
            onChanged: (v) => setState(() => _yearly = v),
          ),
          if (remindersSupported) ...[
            SizedBox(height: 14.dp),
            const Caption('Remind me'),
            SizedBox(height: 8.dp),
            Segments<Remind>(
              values: Remind.values,
              labels: const ['Off', 'On the day', '1 day', '1 week'],
              selected: _remind,
              onChanged: _setRemind,
            ),
            if (_notifyProblem != null) _NotifyProblem(_notifyProblem!),
          ],
          SizedBox(height: 18.dp),
          AnimatedOpacity(
            opacity: _canSave ? 1 : 0.45,
            duration: const Duration(milliseconds: 160),
            child: GlassPress(
              label: 'Save',
              onTap: _save,
              builder: (down) => SizedBox(
                height: 48.dp,
                child: GlassSurface(
                  radius: 24.dp,
                  lit: down,
                  gradient: LinearGradient(
                    begin: Alignment.topCenter,
                    end: Alignment.bottomCenter,
                    colors: [
                      Color.lerp(
                        p.accentRaw,
                        Colors.white,
                        0.12,
                      )!.withValues(alpha: 0.96),
                      Color.lerp(
                        p.accentRaw,
                        Colors.black,
                        0.10,
                      )!.withValues(alpha: 0.96),
                    ],
                  ),
                  child: Center(
                    child: Text(
                      'Save',
                      style: TextStyle(
                        color: Colors.white,
                        fontSize: 15.sp,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
          if (editing) ...[
            SizedBox(height: 6.dp),
            TextButton(
              onPressed: _delete,
              child: Text(
                'Delete',
                style: TextStyle(
                  color: const Color(0xFFE5484D),
                  fontSize: 15.sp,
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

/// One line under the reminder choice when notifications are off.
class _NotifyProblem extends StatelessWidget {
  const _NotifyProblem(this.answer);
  final NotifyAnswer answer;

  @override
  Widget build(BuildContext context) {
    final p = Pal.of(context);
    final blocked = answer == NotifyAnswer.blocked;
    return Padding(
      padding: EdgeInsets.only(top: 8.dp),
      child: Row(
        children: [
          Expanded(
            child: Text(
              blocked
                  ? 'Notifications are off for Dates'
                  : 'Allow notifications to get reminders',
              style: TextStyle(color: p.sub, fontSize: 13.5.sp),
            ),
          ),
          if (blocked)
            TextButton(
              onPressed: openNotifySettings,
              child: Text(
                'Open settings',
                style: TextStyle(
                  color: p.accent,
                  fontSize: 14.sp,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
        ],
      ),
    );
  }
}
