import 'package:flutter/services.dart';

import 'settings.dart';

/// Reminders for "My dates" (android/.../MyDates.kt). Native books and posts
/// them from the saved list; Dart only asks for the notification permission,
/// and only at the moment a reminder is turned on, never at start.
const remindersChannel = MethodChannel('com.blessing.dates/reminders');

/// Whether this platform has reminders at all (Android only).
bool get remindersSupported => dateIconSupported;

/// How asking for notifications ended.
enum NotifyAnswer {
  /// Notifications are on: the reminder will show.
  allowed,

  /// The user said no just now. Asking again is allowed later.
  refused,

  /// Android will not show the prompt again: only Settings can turn it on.
  blocked,
}

/// Whether the app may post notifications right now.
Future<bool> canNotify() async {
  if (!remindersSupported) return false;
  try {
    return await remindersChannel.invokeMethod<bool>('canNotify') ?? false;
  } on Exception {
    return false;
  }
}

/// Shows Android's "Allow notifications?" prompt when it is needed (Android
/// 13+). Below 13, or once allowed, answers at once without a prompt.
Future<NotifyAnswer> askToNotify() async {
  if (!remindersSupported) return NotifyAnswer.blocked;
  try {
    final r = await remindersChannel.invokeMethod<String>('ask');
    return switch (r) {
      'allowed' => NotifyAnswer.allowed,
      'refused' => NotifyAnswer.refused,
      _ => NotifyAnswer.blocked,
    };
  } on Exception {
    return NotifyAnswer.blocked;
  }
}

/// Opens this app's notification settings.
Future<void> openNotifySettings() async {
  try {
    await remindersChannel.invokeMethod<void>('openSettings');
  } on Exception {
    // No native side: nothing to open.
  }
}
