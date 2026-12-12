import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import '../ui/holidays_screen.dart';
import '../ui/my_dates.dart';
import '../ui/page_motion.dart';
import '../ui/tools.dart';
import 'settings.dart';

/// Opening the app AT something (android/.../Launch.kt): a long-press
/// shortcut on the icon ("add", "holidays", "age", "between") or a
/// reminder's notification (`date:<id>`). Native checks the word first.
const launchChannel = MethodChannel('com.blessing.dates/launch');

/// Takes a request left by a cold start, and acts on later ones as they
/// come. [navigator] is the app's; it is read when a request arrives.
void listenForLaunches(GlobalKey<NavigatorState> navigator) {
  if (!dateIconSupported) return;
  launchChannel.setMethodCallHandler((call) async {
    if (call.method == 'open' && call.arguments is String) {
      _open(navigator, call.arguments as String);
    }
    return null;
  });
  // The first frame first, so the navigator exists.
  WidgetsBinding.instance.addPostFrameCallback((_) async {
    try {
      final open = await launchChannel.invokeMethod<String>('take');
      if (open != null) _open(navigator, open);
    } on Exception {
      // No native side (a test): nothing waiting.
    }
  });
}

void _open(GlobalKey<NavigatorState> navigator, String open) {
  final nav = navigator.currentState;
  final context = navigator.currentContext;
  if (nav == null || context == null || !context.mounted) return;
  // A shortcut lands on its page from the tabs, never stacked on another.
  nav.popUntil((r) => r.isFirst);
  void push(Widget page) => nav.push(AppPageRoute(builder: (_) => page));
  switch (open) {
    case 'add':
      showDateEditor(context);
    case 'holidays':
      push(const HolidaysScreen());
    case 'age':
      push(const AgeScreen());
    case 'between':
      push(const BetweenScreen());
    default:
      if (open.startsWith('date:')) {
        final id = open.substring(5);
        final s = SettingsScope.of(context);
        for (final d in s.myDates) {
          if (d.id == id) {
            showDateEditor(context, existing: d);
            break;
          }
        }
      }
  }
}
