import 'dart:async';
import 'package:flutter/services.dart';

class NoiseEngineState {
  const NoiseEngineState({
    this.isPlaying = false,
    this.isFadingOut = false,
    this.previewDelta = false,
    this.previewTheta = false,
    this.mix = 0.0,
    this.noiseLevel = 1.0,
    this.binaural34 = 0.0,
    this.binaural54 = 0.0,
    this.carrier34 = 147.0,
    this.carrier54 = 104.0,
    this.volume = 0.75,
    this.fadeInSec = 8,
    this.fadeOutSec = 8,
    this.countdownRemainingMs = 0,
    this.alarmEnabled = false,
    this.alarmTriggerMs = 0,
    this.alarmHour = 7,
    this.alarmMinute = 0,
    this.alarmIsTest = false,
    this.lastAlarmFiredMs = 0,
    this.notificationsGranted = false,
    this.exactAlarmGranted = false,
    this.batteryUnrestricted = false,
  });

  final bool isPlaying;
  final bool isFadingOut;
  final bool previewDelta;
  final bool previewTheta;
  final double mix; // 0.0 = 100% Brown, 1.0 = 100% Green
  final double noiseLevel;
  final double binaural34;
  final double binaural54;
  final double carrier34;
  final double carrier54;
  final double volume;
  final int fadeInSec;
  final int fadeOutSec;
  final int countdownRemainingMs;
  final bool alarmEnabled;
  final int alarmTriggerMs;
  final int alarmHour;
  final int alarmMinute;
  final bool alarmIsTest;
  final int lastAlarmFiredMs;
  final bool notificationsGranted;
  final bool exactAlarmGranted;
  final bool batteryUnrestricted;

  bool get allAlarmChecksPassing =>
      notificationsGranted && exactAlarmGranted && batteryUnrestricted;

  int get greenPercent => (mix * 100).round().clamp(0, 100);
  int get brownPercent => 100 - greenPercent;
  bool get hasBinaural => binaural34 > 0.01 || binaural54 > 0.01;

  String get mixLabel {
    final parts = <String>[];
    if (noiseLevel > 0.01) {
      if (greenPercent <= 1) {
        parts.add(hasBinaural ? 'Brown' : 'Brown Noise');
      } else if (greenPercent >= 99) {
        parts.add(hasBinaural ? 'Green' : 'Green Noise');
      } else {
        parts.add('$brownPercent% Brown · $greenPercent% Green');
      }
    }
    if (binaural34 > 0.01) parts.add('3.4 Hz (${carrier34.round()} Hz)');
    if (binaural54 > 0.01) parts.add('5.4 Hz (${carrier54.round()} Hz)');

    if (parts.isEmpty) return 'All layers muted';
    return parts.join(' · ');
  }

  String get formattedAlarmTime {
    final h = alarmHour.toString().padLeft(2, '0');
    final m = alarmMinute.toString().padLeft(2, '0');
    return '$h:$m';
  }

  NoiseEngineState copyWith({
    bool? isPlaying,
    bool? isFadingOut,
    bool? previewDelta,
    bool? previewTheta,
    double? mix,
    double? noiseLevel,
    double? binaural34,
    double? binaural54,
    double? carrier34,
    double? carrier54,
    double? volume,
    int? fadeInSec,
    int? fadeOutSec,
    int? countdownRemainingMs,
    bool? alarmEnabled,
    int? alarmTriggerMs,
    int? alarmHour,
    int? alarmMinute,
    bool? alarmIsTest,
    int? lastAlarmFiredMs,
    bool? notificationsGranted,
    bool? exactAlarmGranted,
    bool? batteryUnrestricted,
  }) {
    return NoiseEngineState(
      isPlaying: isPlaying ?? this.isPlaying,
      isFadingOut: isFadingOut ?? this.isFadingOut,
      previewDelta: previewDelta ?? this.previewDelta,
      previewTheta: previewTheta ?? this.previewTheta,
      mix: mix ?? this.mix,
      noiseLevel: noiseLevel ?? this.noiseLevel,
      binaural34: binaural34 ?? this.binaural34,
      binaural54: binaural54 ?? this.binaural54,
      carrier34: carrier34 ?? this.carrier34,
      carrier54: carrier54 ?? this.carrier54,
      volume: volume ?? this.volume,
      fadeInSec: fadeInSec ?? this.fadeInSec,
      fadeOutSec: fadeOutSec ?? this.fadeOutSec,
      countdownRemainingMs: countdownRemainingMs ?? this.countdownRemainingMs,
      alarmEnabled: alarmEnabled ?? this.alarmEnabled,
      alarmTriggerMs: alarmTriggerMs ?? this.alarmTriggerMs,
      alarmHour: alarmHour ?? this.alarmHour,
      alarmMinute: alarmMinute ?? this.alarmMinute,
      alarmIsTest: alarmIsTest ?? this.alarmIsTest,
      lastAlarmFiredMs: lastAlarmFiredMs ?? this.lastAlarmFiredMs,
      notificationsGranted: notificationsGranted ?? this.notificationsGranted,
      exactAlarmGranted: exactAlarmGranted ?? this.exactAlarmGranted,
      batteryUnrestricted: batteryUnrestricted ?? this.batteryUnrestricted,
    );
  }

  factory NoiseEngineState.fromMap(Map<dynamic, dynamic> map) {
    return NoiseEngineState(
      isPlaying: map['isPlaying'] == true,
      isFadingOut: map['isFadingOut'] == true,
      previewDelta: map['previewDelta'] == true,
      previewTheta: map['previewTheta'] == true,
      mix: (map['mix'] as num?)?.toDouble() ?? 0.0,
      noiseLevel: (map['noiseLevel'] as num?)?.toDouble() ?? 1.0,
      binaural34: (map['binaural34'] as num?)?.toDouble() ?? 0.0,
      binaural54: (map['binaural54'] as num?)?.toDouble() ?? 0.0,
      carrier34: (map['carrier34'] as num?)?.toDouble() ?? 147.0,
      carrier54: (map['carrier54'] as num?)?.toDouble() ?? 104.0,
      volume: (map['volume'] as num?)?.toDouble() ?? 0.75,
      fadeInSec: (map['fadeInSec'] as num?)?.toInt() ?? 8,
      fadeOutSec: (map['fadeOutSec'] as num?)?.toInt() ?? 8,
      countdownRemainingMs: (map['countdownRemainingMs'] as num?)?.toInt() ?? 0,
      alarmEnabled: map['alarmEnabled'] == true,
      alarmTriggerMs: (map['alarmTriggerMs'] as num?)?.toInt() ?? 0,
      alarmHour: (map['alarmHour'] as num?)?.toInt() ?? 7,
      alarmMinute: (map['alarmMinute'] as num?)?.toInt() ?? 0,
      alarmIsTest: map['alarmIsTest'] == true,
      lastAlarmFiredMs: (map['lastAlarmFiredMs'] as num?)?.toInt() ?? 0,
      notificationsGranted: map['notificationsGranted'] == true,
      exactAlarmGranted: map['exactAlarmGranted'] == true,
      batteryUnrestricted: map['batteryUnrestricted'] == true,
    );
  }
}

class NoiseEngine {
  static const _method = MethodChannel('com.ninesisters.noise/engine');
  static const _events = EventChannel('com.ninesisters.noise/state');

  Stream<NoiseEngineState> get stateStream => _events
      .receiveBroadcastStream()
      .where((event) => event is Map)
      .map((event) => NoiseEngineState.fromMap(event as Map));

  Future<NoiseEngineState> getState() async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>('getState');
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> togglePlay() async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>('togglePlay');
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setPreview({
    required bool delta,
    required bool theta,
  }) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setPreview',
      {'delta': delta, 'theta': theta},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setMix(double mix) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setMix',
      {'mix': mix.clamp(0.0, 1.0)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setNoiseLevel(double level) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setNoiseLevel',
      {'level': level.clamp(0.0, 1.0)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setBinaural34(double level) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setBinaural34',
      {'level': level.clamp(0.0, 1.0)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setBinaural54(double level) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setBinaural54',
      {'level': level.clamp(0.0, 1.0)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setCarrier34(double hz) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setCarrier34',
      {'hz': hz.clamp(50.0, 300.0)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setCarrier54(double hz) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setCarrier54',
      {'hz': hz.clamp(50.0, 300.0)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setVolume(double volume) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setVolume',
      {'volume': volume.clamp(0.0, 1.0)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setFadeIn(int seconds) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setFadeIn',
      {'seconds': seconds.clamp(0, 30)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setFadeOut(int seconds) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setFadeOut',
      {'seconds': seconds.clamp(0, 30)},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setCountdownSeconds(int seconds) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setCountdown',
      {'seconds': seconds},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> setAlarm(int hour, int minute) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'setAlarm',
      {'hour': hour, 'minute': minute},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> scheduleTestAlarm({int delaySeconds = 15}) async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>(
      'scheduleTestAlarm',
      {'delaySeconds': delaySeconds},
    );
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<NoiseEngineState> cancelAlarm() async {
    final res = await _method.invokeMethod<Map<dynamic, dynamic>>('cancelAlarm');
    return res != null ? NoiseEngineState.fromMap(res) : const NoiseEngineState();
  }

  Future<String> requestAddQuickSettingsTile() async {
    final res = await _method.invokeMethod<String>('requestAddQuickSettingsTile');
    return res ?? 'manual';
  }

  Future<void> requestNotifications() =>
      _method.invokeMethod('requestNotifications');

  Future<void> openExactAlarmSettings() =>
      _method.invokeMethod('openExactAlarmSettings');

  Future<void> requestIgnoreBatteryOptimizations() =>
      _method.invokeMethod('requestIgnoreBatteryOptimizations');
}
