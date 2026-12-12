import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:intl/intl.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../logic/holidays.dart';
import '../logic/my_dates.dart';

/// Accent colours the user can pick. Each has a light and a dark gradient
/// behind the glass, so the refraction always has colour to bend.
class Accent {
  const Accent(this.name, this.color, this.light, this.dark);
  final String name;
  final Color color;
  final List<Color> light;
  final List<Color> dark;
}

// Coral, Ocean, Iris and Rose were toned to sit beside Mint, Sunset and
// Graphite (owner, 2026-11-25: those three looked right, the rest too loud):
// same hues, saturation brought from 76-89% to 55-65%, a touch deeper.
// Graphite took a touch of blue the same day, and read as a second Ocean
// (owner, 2026-11-26). It is a neutral charcoal again; in dark mode it is
// lifted to a bright silver, so a choice stands out by brightness, not hue
// (Pal._readable, OnePalette.readablePrimary).
const accents = <Accent>[
  Accent(
    'Coral',
    Color(0xFFD9584A),
    [
      Color(0xFFFFE3D6),
      Color(0xFFFFC7C2),
      Color(0xFFF6D3F0),
      Color(0xFFDCE4FF),
    ],
    [
      Color(0xFF2A0F17),
      Color(0xFF4A1625),
      Color(0xFF2B1640),
      Color(0xFF0F1530),
    ],
  ),
  Accent(
    'Ocean',
    Color(0xFF3B7BDB),
    [
      Color(0xFFD7ECFF),
      Color(0xFFC6DBFF),
      Color(0xFFD9D2FF),
      Color(0xFFCFF4EE),
    ],
    [
      Color(0xFF07152E),
      Color(0xFF0B2654),
      Color(0xFF1B1748),
      Color(0xFF052A2E),
    ],
  ),
  Accent(
    'Iris',
    Color(0xFF7068E0),
    [
      Color(0xFFE6E0FF),
      Color(0xFFD4CCFF),
      Color(0xFFF3D6F7),
      Color(0xFFD6E6FF),
    ],
    [
      Color(0xFF130E30),
      Color(0xFF241A57),
      Color(0xFF341544),
      Color(0xFF0E1A3A),
    ],
  ),
  Accent(
    'Mint',
    Color(0xFF14A37F),
    [
      Color(0xFFD5F5EA),
      Color(0xFFC9EEDF),
      Color(0xFFD8ECFF),
      Color(0xFFF1F6D2),
    ],
    [
      Color(0xFF06221B),
      Color(0xFF0A3A2D),
      Color(0xFF0B2338),
      Color(0xFF1E2A10),
    ],
  ),
  Accent(
    'Sunset',
    Color(0xFFF08A1D),
    [
      Color(0xFFFFEBD0),
      Color(0xFFFFD6B8),
      Color(0xFFFFCFD9),
      Color(0xFFF4E2FF),
    ],
    [
      Color(0xFF2A1606),
      Color(0xFF45220C),
      Color(0xFF3F1222),
      Color(0xFF231536),
    ],
  ),
  Accent(
    'Rose',
    Color(0xFFD04F80),
    [
      Color(0xFFFFDDEA),
      Color(0xFFFFCCE0),
      Color(0xFFEAD6FF),
      Color(0xFFFFE6D6),
    ],
    [
      Color(0xFF2B0A18),
      Color(0xFF4A1030),
      Color(0xFF2A1446),
      Color(0xFF331707),
    ],
  ),
  Accent(
    'Graphite',
    Color(0xFF474C54),
    [
      Color(0xFFEFEFF1),
      Color(0xFFE0E1E4),
      Color(0xFFE8E7EA),
      Color(0xFFE1E3E3),
    ],
    [
      Color(0xFF0F0F11),
      Color(0xFF1C1D20),
      Color(0xFF1D1C20),
      Color(0xFF141617),
    ],
  ),
];

/// Date formats on offer, as intl patterns. The label is what the user sees.
const dateFormats = <String>[
  'd MMM yyyy',
  'dd/MM/yyyy',
  'MM/dd/yyyy',
  'yyyy-MM-dd',
  'EEE, d MMM yyyy',
];

enum Appearance { system, light, dark }

/// Whether this platform has the daily date icon at all (Android only).
bool get dateIconSupported =>
    !kIsWeb && defaultTargetPlatform == TargetPlatform.android;

/// The native "Daily date icon" switch. Native (DateIcon.kt) owns the value;
/// Dart only reads it at start and asks native to change it.
const dateIconChannel = MethodChannel('com.blessing.dates/date_icon');

class Settings extends ChangeNotifier {
  Settings._(this._prefs, this._dailyIcon);

  static Future<Settings> load() async {
    final prefs = await SharedPreferences.getInstance();
    var daily = true;
    if (dateIconSupported) {
      try {
        daily =
            await dateIconChannel.invokeMethod<bool>('getDailyIcon') ?? true;
      } on Exception {
        // No native side (a test, a host without the channel): the default.
      }
    }
    final s = Settings._(prefs, daily);
    // The widget reads the holiday list from prefs; an app update may bring
    // a new year's list, so it is written again at every start.
    if (s.holidays) s._writeHolidayList();
    return s;
  }

  final SharedPreferences _prefs;

  /// "Daily date icon": the launcher icon shows today's date. Off keeps one
  /// fixed icon. Seeded from native at start; native is the source of truth.
  bool get dailyIcon => _dailyIcon;
  bool _dailyIcon;
  set dailyIcon(bool v) {
    if (v == _dailyIcon) return;
    _dailyIcon = v;
    notifyListeners();
    _sendDailyIcon(v);
  }

  Future<void> _sendDailyIcon(bool v) async {
    try {
      final stored = await dateIconChannel.invokeMethod<bool>('setDailyIcon', {
        'on': v,
      });
      // Native's answer wins should it refuse this change, unless the user
      // has flipped the switch again since (a later call is on its way).
      if (stored != null && stored != v && _dailyIcon == v) {
        _dailyIcon = stored;
        notifyListeners();
      }
    } on Exception {
      // No native side: the switch still reads what the user chose.
    }
  }

  Appearance get appearance =>
      Appearance.values[(_prefs.getInt('appearance') ?? 0).clamp(0, 2)];
  set appearance(Appearance v) =>
      _set(() => _prefs.setInt('appearance', v.index));

  Accent get accent =>
      accents[(_prefs.getInt('accent') ?? 4).clamp(0, accents.length - 1)];
  int get accentIndex => accents.indexOf(accent);
  set accentIndex(int i) => _set(() => _prefs.setInt('accent', i));

  String get dateFormat {
    final f = _prefs.getString('date_format');
    return dateFormats.contains(f) ? f! : dateFormats.first;
  }

  set dateFormat(String v) => _set(() => _prefs.setString('date_format', v));

  bool get use24h => _prefs.getBool('use_24h') ?? false;
  set use24h(bool v) => _set(() => _prefs.setBool('use_24h', v));

  /// Monday first (ISO weeks) is the default; Sunday first uses US weeks.
  bool get mondayFirst => _prefs.getBool('monday_first') ?? true;
  set mondayFirst(bool v) => _set(() => _prefs.setBool('monday_first', v));

  bool get showShare => _prefs.getBool('show_share') ?? true;
  set showShare(bool v) => _set(() => _prefs.setBool('show_share', v));

  /// Working week for the working-days tool (1 = Monday .. 7 = Sunday).
  Set<int> get workdays {
    final l = _prefs.getStringList('workdays');
    if (l == null) return {1, 2, 3, 4, 5};
    return l.map(int.parse).where((d) => d >= 1 && d <= 7).toSet();
  }

  set workdays(Set<int> v) => _set(
    () => _prefs.setStringList(
      'workdays',
      (v.toList()..sort()).map((e) => '$e').toList(),
    ),
  );

  /// "My dates": the dates the user saved, kept on the phone only. Native
  /// reads the same key for the widget and the reminders (MyDates.kt).
  List<SavedDate> get myDates =>
      _myDates ??= decodeSavedDates(_prefs.getString('my_dates'));
  List<SavedDate>? _myDates;

  set myDates(List<SavedDate> v) {
    _myDates = List.unmodifiable(v.take(maxSavedDates));
    _set(() => _prefs.setString('my_dates', encodeSavedDates(_myDates!)));
  }

  /// Adds [s], or replaces the saved date with the same id.
  void saveDate(SavedDate s) {
    final list = [...myDates];
    final i = list.indexWhere((e) => e.id == s.id);
    if (i >= 0) {
      list[i] = s;
    } else {
      list.add(s);
    }
    myDates = list;
  }

  void deleteDate(String id) => myDates = [...myDates.where((e) => e.id != id)];

  /// India's holidays on Today and the Coming up widget. On by default on
  /// a phone set to India; off elsewhere until the user turns it on.
  bool get holidays =>
      _prefs.getBool('holidays') ??
      WidgetsBinding.instance.platformDispatcher.locale.countryCode == 'IN';
  set holidays(bool v) {
    if (v) _writeHolidayList();
    _set(() => _prefs.setBool('holidays', v));
  }

  void _writeHolidayList() {
    final list = encodeHolidaysForWidget();
    if (_prefs.getString('holiday_list') != list) {
      _prefs.setString('holiday_list', list);
    }
  }

  String date(DateTime d) => DateFormat(dateFormat).format(d);
  String time(DateTime d) => DateFormat(use24h ? 'HH:mm' : 'h:mm a').format(d);

  void _set(Future<bool> Function() write) {
    write();
    notifyListeners();
  }
}

/// Makes [Settings] reachable from any widget and rebuilds them on change.
class SettingsScope extends InheritedNotifier<Settings> {
  const SettingsScope({
    super.key,
    required Settings settings,
    required super.child,
  }) : super(notifier: settings);

  static Settings of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<SettingsScope>()!.notifier!;
}
