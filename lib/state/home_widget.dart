import 'package:flutter/services.dart';

import 'settings.dart';

/// The "Today" home-screen widget (android/.../TodayWidget.kt), Android only.
/// The widget draws itself natively and follows the app's colour and week
/// rule by itself; Dart only offers to put one on the home screen.
const homeWidgetChannel = MethodChannel('com.blessing.dates/widget');

/// Whether the platform has the widget at all.
bool get homeWidgetSupported => dateIconSupported;

/// How the ask to add the widget ended.
enum PinResult {
  /// The home screen is showing its own "Add widget" confirmation.
  asked,

  /// This home screen cannot add widgets for an app (Android 7, or a
  /// launcher that does not allow it): the user adds it by hand.
  byHand,
}

/// Asks the home screen to add a Today widget. Never throws: with no native
/// side (a test) the answer is [PinResult.byHand].
Future<PinResult> pinHomeWidget() async {
  try {
    final asked = await homeWidgetChannel.invokeMethod<bool>('pin') ?? false;
    return asked ? PinResult.asked : PinResult.byHand;
  } on Exception {
    return PinResult.byHand;
  }
}

/// The steps to add it by hand, in the words most home screens use.
const pinByHandSteps =
    'Touch and hold the home screen, tap Widgets, then find Dates';
