import 'dart:async';
import 'dart:math' as math;
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'noise_engine.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.light,
      systemNavigationBarColor: Color(0xFF0A0C10),
      systemNavigationBarIconBrightness: Brightness.light,
    ),
  );
  runApp(const NoiseApp());
}

class NoiseApp extends StatelessWidget {
  const NoiseApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Noise',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        brightness: Brightness.dark,
        scaffoldBackgroundColor: const Color(0xFF0A0C10),
        colorScheme: ColorScheme.dark(
          surface: const Color(0xFF141820),
          primary: const Color(0xFFD69A64),
          secondary: const Color(0xFF5FA87C),
        ),
        useMaterial3: true,
      ),
      home: const NoiseHomeScreen(),
    );
  }
}

class NoiseHomeScreen extends StatefulWidget {
  const NoiseHomeScreen({super.key, this.engine});

  final NoiseEngine? engine;

  @override
  State<NoiseHomeScreen> createState() => _NoiseHomeScreenState();
}

class _NoiseHomeScreenState extends State<NoiseHomeScreen>
    with SingleTickerProviderStateMixin, WidgetsBindingObserver {
  late final NoiseEngine _engine;
  NoiseEngineState _state = const NoiseEngineState();
  final ValueNotifier<NoiseEngineState> _stateNotifier =
      ValueNotifier<NoiseEngineState>(const NoiseEngineState());
  StreamSubscription<NoiseEngineState>? _sub;
  Timer? _uiTick;
  late final AnimationController _pulseController;

  static const _brownColor = Color(0xFFD08C54);
  static const _greenColor = Color(0xFF56A878);
  static const _deltaColor = Color(0xFF9B7BFF);
  static const _thetaColor = Color(0xFF5B9BF0);

  Color get _accentColor {
    final base = Color.lerp(_brownColor, _greenColor, _state.mix) ?? _brownColor;
    if (_state.noiseLevel <= 0.01 && _state.hasBinaural) {
      return _state.binaural34 >= _state.binaural54 ? _deltaColor : _thetaColor;
    }
    if (_state.hasBinaural) {
      final waveTint = _state.binaural34 >= _state.binaural54 ? _deltaColor : _thetaColor;
      final binStrength = ((_state.binaural34 + _state.binaural54) * 0.25).clamp(0.0, 0.45);
      return Color.lerp(base, waveTint, binStrength) ?? base;
    }
    return base;
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _engine = widget.engine ?? NoiseEngine();

    _pulseController = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 2400),
    );

    _initEngine();
    _uiTick = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      if (_state.countdownRemainingMs > 0 || _state.alarmEnabled) {
        _refreshState();
      }
    });
  }

  Future<void> _initEngine() async {
    try {
      _sub = _engine.stateStream.listen(_applyState, onError: (_) {});
      final initial = await _engine.getState();
      _applyState(initial);
    } on MissingPluginException {
      // Allows widget tests to run cleanly without Android platform channels.
    }
  }

  Future<void> _refreshState() async {
    try {
      final latest = await _engine.getState();
      _applyState(latest);
    } on MissingPluginException {
      // Ignore in test environments.
    }
  }

  void _applyState(NoiseEngineState next) {
    if (!mounted) return;
    _stateNotifier.value = next;
    setState(() {
      _state = next;
    });
    if (next.isPlaying) {
      if (!_pulseController.isAnimating) {
        _pulseController.repeat(reverse: true);
      }
    } else {
      _pulseController.stop();
      _pulseController.value = 0.0;
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _refreshState();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _sub?.cancel();
    _uiTick?.cancel();
    _pulseController.dispose();
    _stateNotifier.dispose();
    super.dispose();
  }

  Future<void> _togglePlay() async {
    HapticFeedback.mediumImpact();
    try {
      final next = await _engine.togglePlay();
      _applyState(next);
    } on MissingPluginException {
      _applyState(_state.copyWith(isPlaying: !_state.isPlaying));
    }
  }

  String _formatCountdown(int ms) {
    final totalSec = (ms / 1000).ceil();
    final hours = totalSec ~/ 3600;
    final mins = (totalSec % 3600) ~/ 60;
    final secs = totalSec % 60;
    if (hours > 0) {
      return '$hours:${mins.toString().padLeft(2, '0')}:${secs.toString().padLeft(2, '0')}';
    }
    return '${mins.toString().padLeft(2, '0')}:${secs.toString().padLeft(2, '0')}';
  }

  String _formatAlarmBadge() {
    if (!_state.alarmEnabled) return '';
    if (_state.alarmIsTest) {
      final remSec = ((_state.alarmTriggerMs - DateTime.now().millisecondsSinceEpoch) / 1000)
          .ceil()
          .clamp(0, 999);
      return '${remSec}s';
    }
    return _state.formattedAlarmTime;
  }

  void _openSettingsSheet() {
    HapticFeedback.selectionClick();
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      backgroundColor: const Color(0xFF141820),
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
      ),
      builder: (ctx) {
        double localMix = _state.mix;
        double localNoiseLevel = _state.noiseLevel;
        double localBin34 = _state.binaural34;
        double localBin54 = _state.binaural54;
        double localCarrier34 = _state.carrier34;
        double localCarrier54 = _state.carrier54;
        double localVol = _state.volume;
        int localFadeIn = _state.fadeInSec;
        int localFadeOut = _state.fadeOutSec;
        bool localPreviewDelta = _state.previewDelta;
        bool localPreviewTheta = _state.previewTheta;

        return StatefulBuilder(
          builder: (context, setModalState) {
            final greenPct = (localMix * 100).round();
            final brownPct = 100 - greenPct;
            final accent = Color.lerp(_brownColor, _greenColor, localMix) ?? _brownColor;

            Future<void> updateMix(double val) async {
              setModalState(() => localMix = val);
              setState(() => _state = _state.copyWith(mix: val));
              try {
                await _engine.setMix(val);
              } on MissingPluginException {
                // ignore
              }
            }

            Future<void> updateNoiseLevel(double val) async {
              setModalState(() => localNoiseLevel = val);
              setState(() => _state = _state.copyWith(noiseLevel: val));
              try {
                await _engine.setNoiseLevel(val);
              } on MissingPluginException {
                // ignore
              }
            }

            Future<void> updateBin34(double val) async {
              setModalState(() => localBin34 = val);
              setState(() => _state = _state.copyWith(binaural34: val));
              try {
                await _engine.setBinaural34(val);
              } on MissingPluginException {
                // ignore
              }
            }

            Future<void> updateBin54(double val) async {
              setModalState(() => localBin54 = val);
              setState(() => _state = _state.copyWith(binaural54: val));
              try {
                await _engine.setBinaural54(val);
              } on MissingPluginException {
                // ignore
              }
            }

            Future<void> updateCarrier34(double hz) async {
              setModalState(() => localCarrier34 = hz);
              setState(() => _state = _state.copyWith(carrier34: hz));
              try {
                await _engine.setCarrier34(hz);
              } on MissingPluginException {
                // ignore
              }
            }

            Future<void> updateCarrier54(double hz) async {
              setModalState(() => localCarrier54 = hz);
              setState(() => _state = _state.copyWith(carrier54: hz));
              try {
                await _engine.setCarrier54(hz);
              } on MissingPluginException {
                // ignore
              }
            }

            Future<void> togglePreview({required bool isDelta}) async {
              HapticFeedback.lightImpact();
              final nextDelta = isDelta ? !localPreviewDelta : localPreviewDelta;
              final nextTheta = isDelta ? localPreviewTheta : !localPreviewTheta;

              setModalState(() {
                localPreviewDelta = nextDelta;
                localPreviewTheta = nextTheta;
              });

              if (nextDelta && localBin34 <= 0.01) {
                await updateBin34(0.5);
              }
              if (nextTheta && localBin54 <= 0.01) {
                await updateBin54(0.5);
              }

              try {
                final next = await _engine.setPreview(
                  delta: nextDelta,
                  theta: nextTheta,
                );
                _applyState(
                  next.copyWith(
                    previewDelta: nextDelta,
                    previewTheta: nextTheta,
                  ),
                );
              } on MissingPluginException {
                _applyState(
                  _state.copyWith(
                    previewDelta: nextDelta,
                    previewTheta: nextTheta,
                    isPlaying: nextDelta || nextTheta,
                  ),
                );
              }
            }

            Future<void> updateVol(double val) async {
              setModalState(() => localVol = val);
              setState(() => _state = _state.copyWith(volume: val));
              try {
                await _engine.setVolume(val);
              } on MissingPluginException {
                // ignore
              }
            }

            Future<void> updateFadeIn(int secs) async {
              setModalState(() => localFadeIn = secs);
              setState(() => _state = _state.copyWith(fadeInSec: secs));
              try {
                await _engine.setFadeIn(secs);
              } on MissingPluginException {
                // ignore
              }
            }

            Future<void> updateFadeOut(int secs) async {
              setModalState(() => localFadeOut = secs);
              setState(() => _state = _state.copyWith(fadeOutSec: secs));
              try {
                await _engine.setFadeOut(secs);
              } on MissingPluginException {
                // ignore
              }
            }

            return DraggableScrollableSheet(
              initialChildSize: 0.78,
              minChildSize: 0.45,
              maxChildSize: 0.92,
              expand: false,
              builder: (context, scrollController) {
                return SafeArea(
                  child: ListView(
                    controller: scrollController,
                    padding: const EdgeInsets.fromLTRB(24, 14, 24, 28),
                    children: [
                      Center(
                        child: Container(
                          width: 40,
                          height: 4,
                          decoration: BoxDecoration(
                            color: Colors.white24,
                            borderRadius: BorderRadius.circular(2),
                          ),
                        ),
                      ),
                      const SizedBox(height: 18),
                      const Text(
                        'Settings',
                        style: TextStyle(
                          fontSize: 20,
                          fontWeight: FontWeight.w600,
                          color: Colors.white,
                        ),
                      ),
                      const SizedBox(height: 18),

                      // --- Section 1: Brown / Green Noise ---
                      const Text(
                        'NOISE',
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 1.2,
                          color: Colors.white38,
                        ),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          _PresetChip(
                            label: 'Brown',
                            selected: greenPct <= 2,
                            color: _brownColor,
                            onTap: () => updateMix(0.0),
                          ),
                          const SizedBox(width: 10),
                          _PresetChip(
                            label: '50 / 50',
                            selected: greenPct >= 48 && greenPct <= 52,
                            color: Color.lerp(_brownColor, _greenColor, 0.5)!,
                            onTap: () => updateMix(0.5),
                          ),
                          const SizedBox(width: 10),
                          _PresetChip(
                            label: 'Green',
                            selected: greenPct >= 98,
                            color: _greenColor,
                            onTap: () => updateMix(1.0),
                          ),
                        ],
                      ),
                      const SizedBox(height: 14),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          Text(
                            'Brown $brownPct%',
                            style: TextStyle(
                              color: _brownColor.withValues(alpha: 0.95),
                              fontWeight: FontWeight.w600,
                              fontSize: 13,
                            ),
                          ),
                          Text(
                            'Green $greenPct%',
                            style: TextStyle(
                              color: _greenColor.withValues(alpha: 0.95),
                              fontWeight: FontWeight.w600,
                              fontSize: 13,
                            ),
                          ),
                        ],
                      ),
                      SliderTheme(
                        data: SliderTheme.of(context).copyWith(
                          activeTrackColor: accent,
                          inactiveTrackColor: Colors.white12,
                          thumbColor: accent,
                          overlayColor: accent.withValues(alpha: 0.18),
                        ),
                        child: Slider(
                          value: localMix,
                          min: 0.0,
                          max: 1.0,
                          onChanged: updateMix,
                        ),
                      ),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          const Text(
                            'Noise Level',
                            style: TextStyle(color: Colors.white70, fontSize: 14),
                          ),
                          Text(
                            '${(localNoiseLevel * 100).round()}%',
                            style: const TextStyle(color: Colors.white70, fontSize: 14),
                          ),
                        ],
                      ),
                      SliderTheme(
                        data: SliderTheme.of(context).copyWith(
                          activeTrackColor: accent,
                          inactiveTrackColor: Colors.white12,
                          thumbColor: accent,
                        ),
                        child: Slider(
                          value: localNoiseLevel,
                          min: 0.0,
                          max: 1.0,
                          onChanged: updateNoiseLevel,
                        ),
                      ),

                      const Divider(color: Colors.white12, height: 28),

                      // --- Section 2: Enveloped Binaural Layers ---
                      const Text(
                        'BINAURAL',
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 1.2,
                          color: Colors.white38,
                        ),
                      ),
                      const SizedBox(height: 12),
                      _BinauralControlCard(
                        title: '3.4 Hz Delta',
                        level: localBin34,
                        carrierHz: localCarrier34,
                        accent: _deltaColor,
                        borderGradient: const [
                          Color(0xFFC084FC),
                          Color(0xFF7C3AED),
                          Color(0xFF818CF8),
                        ],
                        isPlaying: localPreviewDelta,
                        onToggleInstantPlay: () => togglePreview(isDelta: true),
                        onLevelChanged: updateBin34,
                        onCarrierChanged: updateCarrier34,
                      ),
                      const SizedBox(height: 14),
                      _BinauralControlCard(
                        title: '5.4 Hz Theta',
                        level: localBin54,
                        carrierHz: localCarrier54,
                        accent: _thetaColor,
                        borderGradient: const [
                          Color(0xFF38BDF8),
                          Color(0xFF2563EB),
                          Color(0xFF60A5FA),
                        ],
                        isPlaying: localPreviewTheta,
                        onToggleInstantPlay: () => togglePreview(isDelta: false),
                        onLevelChanged: updateBin54,
                        onCarrierChanged: updateCarrier54,
                      ),

                      const Divider(color: Colors.white12, height: 28),

                      // --- Section 3: Master Volume & Fades ---
                      const Text(
                        'VOLUME & FADES',
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 1.2,
                          color: Colors.white38,
                        ),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          const Text(
                            'Master Volume',
                            style: TextStyle(color: Colors.white70, fontSize: 14),
                          ),
                          Text(
                            '${(localVol * 100).round()}%',
                            style: const TextStyle(color: Colors.white70, fontSize: 14),
                          ),
                        ],
                      ),
                      SliderTheme(
                        data: SliderTheme.of(context).copyWith(
                          activeTrackColor: Colors.white70,
                          inactiveTrackColor: Colors.white12,
                          thumbColor: Colors.white,
                        ),
                        child: Slider(
                          value: localVol,
                          min: 0.05,
                          max: 1.0,
                          onChanged: updateVol,
                        ),
                      ),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          const Text(
                            'Fade In',
                            style: TextStyle(color: Colors.white70, fontSize: 14),
                          ),
                          Text(
                            '${localFadeIn}s',
                            style: const TextStyle(color: Colors.white70, fontSize: 14),
                          ),
                        ],
                      ),
                      SliderTheme(
                        data: SliderTheme.of(context).copyWith(
                          activeTrackColor: accent,
                          inactiveTrackColor: Colors.white12,
                          thumbColor: accent,
                        ),
                        child: Slider(
                          value: localFadeIn.toDouble(),
                          min: 0,
                          max: 30,
                          divisions: 30,
                          onChanged: (v) => updateFadeIn(v.round()),
                        ),
                      ),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          const Text(
                            'Countdown Fade Out',
                            style: TextStyle(color: Colors.white70, fontSize: 14),
                          ),
                          Text(
                            '${localFadeOut}s',
                            style: const TextStyle(color: Colors.white70, fontSize: 14),
                          ),
                        ],
                      ),
                      SliderTheme(
                        data: SliderTheme.of(context).copyWith(
                          activeTrackColor: accent,
                          inactiveTrackColor: Colors.white12,
                          thumbColor: accent,
                        ),
                        child: Slider(
                          value: localFadeOut.toDouble(),
                          min: 0,
                          max: 30,
                          divisions: 30,
                          onChanged: (v) => updateFadeOut(v.round()),
                        ),
                      ),

                      const Divider(color: Colors.white12, height: 28),

                      // --- Section 4: Quick Settings ---
                      const Text(
                        'QUICK SETTINGS',
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 1.2,
                          color: Colors.white38,
                        ),
                      ),
                      const SizedBox(height: 10),
                      SizedBox(
                        width: double.infinity,
                        child: OutlinedButton.icon(
                          style: OutlinedButton.styleFrom(
                            foregroundColor: Colors.white,
                            side: const BorderSide(color: Colors.white24),
                            padding: const EdgeInsets.symmetric(vertical: 13),
                          ),
                          icon: const Icon(Icons.dashboard_customize_outlined),
                          label: const Text('Add Play/Pause Tile to Quick Settings'),
                          onPressed: () async {
                            String status = 'manual';
                            try {
                              status = await _engine.requestAddQuickSettingsTile();
                            } on MissingPluginException {
                              // ignore
                            }
                            if (!mounted) return;
                            final msg = switch (status) {
                              'added' => 'Noise tile added to your Quick Settings!',
                              'already_added' => 'Noise tile is already in your Quick Settings.',
                              'not_added' => 'Tile was not added. You can add it anytime from Quick Settings edit.',
                              _ => 'Pull down Quick Settings → Edit and drag the Noise tile in.',
                            };
                            ScaffoldMessenger.of(this.context).showSnackBar(
                              SnackBar(content: Text(msg)),
                            );
                          },
                        ),
                      ),
                    ],
                  ),
                );
              },
            );
          },
        );
      },
    ).whenComplete(() async {
      if (_state.previewDelta || _state.previewTheta) {
        try {
          final next = await _engine.setPreview(delta: false, theta: false);
          _applyState(next);
        } on MissingPluginException {
          _applyState(
            _state.copyWith(
              previewDelta: false,
              previewTheta: false,
              isPlaying: false,
            ),
          );
        }
      }
    });
  }

  void _openCountdownSheet() {
    HapticFeedback.selectionClick();
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: const Color(0xFF141820),
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
      ),
      builder: (ctx) {
        double customMinutes = 30;
        final presets = [15, 30, 45, 60, 90];
        return StatefulBuilder(
          builder: (context, setModalState) {
            final hasActive = _state.countdownRemainingMs > 0;
            return SafeArea(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(24, 16, 24, 28),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Center(
                      child: Container(
                        width: 40,
                        height: 4,
                        decoration: BoxDecoration(
                          color: Colors.white24,
                          borderRadius: BorderRadius.circular(2),
                        ),
                      ),
                    ),
                    const SizedBox(height: 20),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Text(
                          'Sleep Countdown',
                          style: TextStyle(
                            fontSize: 20,
                            fontWeight: FontWeight.w600,
                            color: Colors.white,
                          ),
                        ),
                        if (hasActive)
                          TextButton(
                            onPressed: () async {
                              try {
                                final s = await _engine.setCountdownSeconds(0);
                                _applyState(s);
                              } on MissingPluginException {
                                _applyState(_state.copyWith(countdownRemainingMs: 0));
                              }
                              if (ctx.mounted) Navigator.pop(ctx);
                            },
                            child: const Text('Cancel Timer'),
                          ),
                      ],
                    ),
                    const SizedBox(height: 6),
                    Text(
                      'Gently fades out noise over your configured ${_state.fadeOutSec}s fade-out.',
                      style: const TextStyle(color: Colors.white54, fontSize: 13),
                    ),
                    const SizedBox(height: 18),
                    Wrap(
                      spacing: 10,
                      runSpacing: 10,
                      children: [
                        for (final m in presets)
                          _PresetChip(
                            label: '${m}m',
                            selected: false,
                            color: _accentColor,
                            onTap: () async {
                              try {
                                final s = await _engine.setCountdownSeconds(m * 60);
                                _applyState(s);
                              } on MissingPluginException {
                                _applyState(
                                  _state.copyWith(
                                    isPlaying: true,
                                    countdownRemainingMs: m * 60 * 1000,
                                  ),
                                );
                              }
                              if (ctx.mounted) Navigator.pop(ctx);
                            },
                          ),
                      ],
                    ),
                    const SizedBox(height: 20),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Text(
                          'Custom duration',
                          style: TextStyle(color: Colors.white70),
                        ),
                        Text(
                          '${customMinutes.round()} min',
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ],
                    ),
                    Slider(
                      value: customMinutes,
                      min: 1,
                      max: 180,
                      divisions: 179,
                      activeColor: _accentColor,
                      onChanged: (v) => setModalState(() => customMinutes = v),
                    ),
                    const SizedBox(height: 8),
                    SizedBox(
                      width: double.infinity,
                      child: FilledButton(
                        style: FilledButton.styleFrom(
                          backgroundColor: _accentColor,
                          foregroundColor: const Color(0xFF0A0C10),
                          padding: const EdgeInsets.symmetric(vertical: 14),
                        ),
                        onPressed: () async {
                          final secs = customMinutes.round() * 60;
                          try {
                            final s = await _engine.setCountdownSeconds(secs);
                            _applyState(s);
                          } on MissingPluginException {
                            _applyState(
                              _state.copyWith(
                                isPlaying: true,
                                countdownRemainingMs: secs * 1000,
                              ),
                            );
                          }
                          if (ctx.mounted) Navigator.pop(ctx);
                        },
                        child: Text('Start ${customMinutes.round()} min Countdown'),
                      ),
                    ),
                  ],
                ),
              ),
            );
          },
        );
      },
    );
  }

  void _openAlarmSheet() {
    HapticFeedback.selectionClick();
    _refreshState();
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      backgroundColor: const Color(0xFF141820),
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
      ),
      builder: (ctx) {
        return ValueListenableBuilder<NoiseEngineState>(
          valueListenable: _stateNotifier,
          builder: (context, state, _) {
            Future<void> pickTime() async {
              final picked = await showTimePicker(
                context: context,
                initialTime: TimeOfDay(
                  hour: state.alarmHour,
                  minute: state.alarmMinute,
                ),
              );
              if (picked == null) return;
              try {
                final s = await _engine.setAlarm(picked.hour, picked.minute);
                _applyState(s);
              } on PlatformException catch (e) {
                if (e.code == 'EXACT_ALARM_PERMISSION_REQUIRED') {
                  await _engine.openExactAlarmSettings();
                  if (mounted) {
                    ScaffoldMessenger.of(this.context).showSnackBar(
                      const SnackBar(
                        content: Text(
                          'Enable "Alarms & reminders" for Noise, then set the alarm again.',
                        ),
                      ),
                    );
                  }
                }
              } on MissingPluginException {
                _applyState(
                  state.copyWith(
                    alarmEnabled: true,
                    alarmHour: picked.hour,
                    alarmMinute: picked.minute,
                    alarmIsTest: false,
                  ),
                );
              }
            }

            return SafeArea(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(24, 16, 24, 28),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Center(
                      child: Container(
                        width: 40,
                        height: 4,
                        decoration: BoxDecoration(
                          color: Colors.white24,
                          borderRadius: BorderRadius.circular(2),
                        ),
                      ),
                    ),
                    const SizedBox(height: 20),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Text(
                          'Alarm',
                          style: TextStyle(
                            fontSize: 20,
                            fontWeight: FontWeight.w600,
                            color: Colors.white,
                          ),
                        ),
                        if (state.alarmEnabled)
                          TextButton(
                            onPressed: () async {
                              try {
                                final s = await _engine.cancelAlarm();
                                _applyState(s);
                              } on MissingPluginException {
                                _applyState(state.copyWith(alarmEnabled: false));
                              }
                            },
                            child: const Text('Turn Off'),
                          ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    InkWell(
                      borderRadius: BorderRadius.circular(20),
                      onTap: pickTime,
                      child: Container(
                        width: double.infinity,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 20,
                          vertical: 18,
                        ),
                        decoration: BoxDecoration(
                          color: const Color(0xFF1C222E),
                          borderRadius: BorderRadius.circular(20),
                          border: Border.all(
                            color: state.alarmEnabled
                                ? _accentColor.withValues(alpha: 0.7)
                                : Colors.white12,
                          ),
                        ),
                        child: Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  state.formattedAlarmTime,
                                  style: const TextStyle(
                                    fontSize: 40,
                                    fontWeight: FontWeight.w300,
                                    color: Colors.white,
                                    letterSpacing: 1.5,
                                  ),
                                ),
                                Text(
                                  state.alarmEnabled
                                      ? (state.alarmIsTest
                                          ? 'Test delayed start armed (setAlarmClock)'
                                          : 'Starts ${state.mixLabel.toLowerCase()} at this time')
                                      : 'Tap time to schedule delayed start',
                                  style: TextStyle(
                                    fontSize: 13,
                                    color: state.alarmEnabled
                                        ? _accentColor
                                        : Colors.white54,
                                  ),
                                ),
                              ],
                            ),
                            Icon(
                              Icons.edit_outlined,
                              color: Colors.white.withValues(alpha: 0.65),
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 14),
                    SizedBox(
                      width: double.infinity,
                      child: OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                          foregroundColor: Colors.white,
                          side: const BorderSide(color: Colors.white24),
                          padding: const EdgeInsets.symmetric(vertical: 13),
                        ),
                        icon: const Icon(Icons.play_circle_outline_rounded),
                        label: const Text('Verify Delayed Start in 15s (Lock screen test)'),
                        onPressed: () async {
                          try {
                            final s = await _engine.scheduleTestAlarm(
                              delaySeconds: 15,
                            );
                            _applyState(s);
                          } on PlatformException catch (e) {
                            if (e.code == 'EXACT_ALARM_PERMISSION_REQUIRED') {
                              await _engine.openExactAlarmSettings();
                              if (mounted) {
                                ScaffoldMessenger.of(this.context).showSnackBar(
                                  const SnackBar(
                                    content: Text(
                                      'Enable "Alarms & reminders" first, then tap Verify again.',
                                    ),
                                  ),
                                );
                              }
                            }
                            return;
                          } on MissingPluginException {
                            // ignore
                          }
                          if (ctx.mounted) {
                            Navigator.pop(ctx);
                          }
                          if (mounted) {
                            ScaffoldMessenger.of(this.context).showSnackBar(
                              const SnackBar(
                                content: Text(
                                  'Delayed start armed for 15s — pause noise & lock your screen to verify!',
                                ),
                              ),
                            );
                          }
                        },
                      ),
                    ),
                    const SizedBox(height: 20),
                    const Text(
                      'PERMISSIONS',
                      style: TextStyle(
                        fontSize: 11,
                        fontWeight: FontWeight.w700,
                        color: Colors.white38,
                        letterSpacing: 1.2,
                      ),
                    ),
                    const SizedBox(height: 8),
                    _CheckRow(
                      label: 'Notifications allowed',
                      ok: state.notificationsGranted,
                      onFix: () async {
                        await _engine.requestNotifications();
                      },
                    ),
                    _CheckRow(
                      label: 'Exact alarm clock permission',
                      ok: state.exactAlarmGranted,
                      onFix: () async {
                        await _engine.openExactAlarmSettings();
                      },
                    ),
                    _CheckRow(
                      label: 'Battery optimization disabled',
                      hint: 'Tap Fix → Battery usage → Allow background activity',
                      ok: state.batteryUnrestricted,
                      onFix: () async {
                        await _engine.requestIgnoreBatteryOptimizations();
                      },
                    ),
                  ],
                ),
              ),
            );
          },
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final accent = _accentColor;
    final countdownBadge = _state.countdownRemainingMs > 0
        ? _formatCountdown(_state.countdownRemainingMs)
        : '';
    final alarmBadge = _formatAlarmBadge();

    return Scaffold(
      body: Stack(
        children: [
          // Subtle neutral ambient backdrop (the proportional halo provides the color)
          const Positioned.fill(
            child: ColoredBox(color: Color(0xFF0A0C10)),
          ),

          // Center giant Play / Pause button with proportional glowing halo
          Center(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                AnimatedBuilder(
                  animation: _pulseController,
                  builder: (context, child) {
                    final pulse = _state.isPlaying ? _pulseController.value : 0.0;
                    final scale = _state.isPlaying ? 1.0 + (pulse * 0.035) : 1.0;
                    return Transform.scale(
                      scale: scale,
                      child: SizedBox(
                        width: 300,
                        height: 300,
                        child: Stack(
                          alignment: Alignment.center,
                          children: [
                            Positioned.fill(
                              child: CustomPaint(
                                painter: _ProportionalHaloPainter(
                                  brownWeight: _state.noiseLevel * (1.0 - _state.mix),
                                  greenWeight: _state.noiseLevel * _state.mix,
                                  deltaWeight: _state.binaural34,
                                  thetaWeight: _state.binaural54,
                                  isPlaying: _state.isPlaying,
                                  pulse: pulse,
                                  buttonRadius: 96.0,
                                  brownColor: _brownColor,
                                  greenColor: _greenColor,
                                  deltaColor: _deltaColor,
                                  thetaColor: _thetaColor,
                                ),
                              ),
                            ),
                            child!,
                          ],
                        ),
                      ),
                    );
                  },
                  child: GestureDetector(
                    onTap: _togglePlay,
                    child: AnimatedContainer(
                      duration: const Duration(milliseconds: 280),
                      curve: Curves.easeOutCubic,
                      width: 192,
                      height: 192,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: _state.isPlaying
                            ? const Color(0xFF12161F).withValues(alpha: 0.92)
                            : const Color(0xFF141820),
                      ),
                      child: Icon(
                        _state.isPlaying
                            ? Icons.pause_rounded
                            : Icons.play_arrow_rounded,
                        size: 84,
                        color: _state.isPlaying
                            ? Colors.white
                            : Colors.white.withValues(alpha: 0.9),
                      ),
                    ),
                  ),
                ),
                const SizedBox(height: 8),
                Text(
                  _state.isFadingOut ? 'Fading out…' : _state.mixLabel,
                  style: TextStyle(
                    fontSize: 15,
                    letterSpacing: 0.6,
                    color: Colors.white.withValues(alpha: 0.65),
                  ),
                ),
              ],
            ),
          ),

          // 3 Corner Buttons: Alarm (top-left), Countdown (top-right), Settings (bottom-left)
          SafeArea(
            child: Stack(
              children: [
                // Top-Left: Alarm
                Positioned(
                  top: 16,
                  left: 16,
                  child: _CornerButton(
                    icon: _state.alarmEnabled
                        ? Icons.alarm_on_rounded
                        : Icons.alarm_rounded,
                    tooltip: 'Alarm',
                    badge: alarmBadge,
                    active: _state.alarmEnabled,
                    accent: accent,
                    warningDot: !_state.allAlarmChecksPassing,
                    onTap: _openAlarmSheet,
                  ),
                ),

                // Top-Right: Countdown
                Positioned(
                  top: 16,
                  right: 16,
                  child: _CornerButton(
                    icon: Icons.timer_outlined,
                    tooltip: 'Countdown',
                    badge: countdownBadge,
                    active: countdownBadge.isNotEmpty,
                    accent: accent,
                    onTap: _openCountdownSheet,
                  ),
                ),

                // Bottom-Left: Settings
                Positioned(
                  bottom: 20,
                  left: 16,
                  child: _CornerButton(
                    icon: Icons.tune_rounded,
                    tooltip: 'Settings',
                    onTap: _openSettingsSheet,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _CornerButton extends StatelessWidget {
  const _CornerButton({
    required this.icon,
    required this.tooltip,
    required this.onTap,
    this.badge = '',
    this.active = false,
    this.accent = const Color(0xFFD08C54),
    this.warningDot = false,
  });

  final IconData icon;
  final String tooltip;
  final VoidCallback onTap;
  final String badge;
  final bool active;
  final Color accent;
  final bool warningDot;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: Material(
        color: Colors.transparent,
        child: InkWell(
          onTap: onTap,
          borderRadius: BorderRadius.circular(28),
          child: Ink(
            padding: EdgeInsets.symmetric(
              horizontal: badge.isEmpty ? 16 : 18,
              vertical: 16,
            ),
            decoration: BoxDecoration(
              color: active
                  ? accent.withValues(alpha: 0.16)
                  : const Color(0xFF141820),
              borderRadius: BorderRadius.circular(28),
              border: Border.all(
                color: active
                    ? accent.withValues(alpha: 0.65)
                    : Colors.white.withValues(alpha: 0.10),
              ),
            ),
            child: Stack(
              clipBehavior: Clip.none,
              children: [
                Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      icon,
                      size: 24,
                      color: active ? accent : Colors.white70,
                    ),
                    if (badge.isNotEmpty) ...[
                      const SizedBox(width: 8),
                      Text(
                        badge,
                        style: TextStyle(
                          fontSize: 14,
                          fontWeight: FontWeight.w600,
                          color: accent,
                        ),
                      ),
                    ],
                  ],
                ),
                if (warningDot)
                  Positioned(
                    top: -4,
                    right: -4,
                    child: Container(
                      width: 9,
                      height: 9,
                      decoration: const BoxDecoration(
                        color: Color(0xFFFFB74D),
                        shape: BoxShape.circle,
                      ),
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

class _ProportionalHaloPainter extends CustomPainter {
  const _ProportionalHaloPainter({
    required this.brownWeight,
    required this.greenWeight,
    required this.deltaWeight,
    required this.thetaWeight,
    required this.isPlaying,
    required this.pulse,
    required this.buttonRadius,
    required this.brownColor,
    required this.greenColor,
    required this.deltaColor,
    required this.thetaColor,
  });

  final double brownWeight;
  final double greenWeight;
  final double deltaWeight;
  final double thetaWeight;
  final bool isPlaying;
  final double pulse;
  final double buttonRadius;
  final Color brownColor;
  final Color greenColor;
  final Color deltaColor;
  final Color thetaColor;

  Shader _buildSweepShader(
    Rect rect,
    List<(double, Color)> segments,
    double total,
    double alpha,
  ) {
    if (segments.length == 1) {
      final c = segments.first.$2.withValues(alpha: alpha);
      return SweepGradient(colors: [c, c]).createShader(rect);
    }

    final colors = <Color>[];
    final stops = <double>[];

    final seamColor = Color.lerp(
      segments.last.$2,
      segments.first.$2,
      0.5,
    )!
        .withValues(alpha: alpha);

    colors.add(seamColor);
    stops.add(0.0);

    double cursor = 0.0;
    for (final seg in segments) {
      final fraction = seg.$1 / total;
      final start = cursor;
      final end = cursor + fraction;
      final feather = math.min(0.032, fraction * 0.28);
      final c = seg.$2.withValues(alpha: alpha);

      colors.add(c);
      stops.add(start + feather);
      colors.add(c);
      stops.add(end - feather);

      cursor = end;
    }

    colors.add(seamColor);
    stops.add(1.0);

    return SweepGradient(
      colors: colors,
      stops: stops,
      transform: const GradientRotation(-math.pi / 2),
    ).createShader(rect);
  }

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final rect = Rect.fromCircle(center: center, radius: buttonRadius + 24);

    final segments = <(double, Color)>[
      (brownWeight, brownColor),
      (greenWeight, greenColor),
      (deltaWeight, deltaColor),
      (thetaWeight, thetaColor),
    ].where((s) => s.$1 > 0.005).toList();

    if (segments.isEmpty) {
      final rimPaint = Paint()
        ..color = Colors.white.withValues(alpha: 0.14)
        ..style = PaintingStyle.stroke
        ..strokeWidth = 1.5;
      canvas.drawCircle(center, buttonRadius, rimPaint);
      return;
    }

    final total = segments.fold<double>(0.0, (sum, s) => sum + s.$1);

    // 1. Wide ambient bloom radiating outward
    final outerBloomPaint = Paint()
      ..shader = _buildSweepShader(
        rect,
        segments,
        total,
        isPlaying ? 0.34 + (pulse * 0.18) : 0.10,
      )
      ..style = PaintingStyle.stroke
      ..strokeWidth = isPlaying ? 34.0 + (pulse * 12.0) : 16.0
      ..maskFilter = MaskFilter.blur(BlurStyle.normal, isPlaying ? 36.0 : 18.0);
    canvas.drawCircle(center, buttonRadius + 6, outerBloomPaint);

    // 2. Core luminous halo hugging the button edge
    final coreHaloPaint = Paint()
      ..shader = _buildSweepShader(
        rect,
        segments,
        total,
        isPlaying ? 0.72 + (pulse * 0.22) : 0.24,
      )
      ..style = PaintingStyle.stroke
      ..strokeWidth = isPlaying ? 14.0 + (pulse * 4.0) : 7.0
      ..maskFilter = MaskFilter.blur(BlurStyle.normal, isPlaying ? 14.0 : 7.0);
    canvas.drawCircle(center, buttonRadius + 1, coreHaloPaint);

    // 3. Crisp thin glowing rim right on the button edge
    final rimPaint = Paint()
      ..shader = _buildSweepShader(
        rect,
        segments,
        total,
        isPlaying ? 0.95 : 0.42,
      )
      ..style = PaintingStyle.stroke
      ..strokeWidth = isPlaying ? 2.6 : 1.6;
    canvas.drawCircle(center, buttonRadius, rimPaint);
  }

  @override
  bool shouldRepaint(covariant _ProportionalHaloPainter old) {
    return old.brownWeight != brownWeight ||
        old.greenWeight != greenWeight ||
        old.deltaWeight != deltaWeight ||
        old.thetaWeight != thetaWeight ||
        old.isPlaying != isPlaying ||
        old.pulse != pulse;
  }
}

class _BinauralControlCard extends StatelessWidget {
  const _BinauralControlCard({
    required this.title,
    required this.level,
    required this.carrierHz,
    required this.accent,
    required this.borderGradient,
    required this.isPlaying,
    required this.onToggleInstantPlay,
    required this.onLevelChanged,
    required this.onCarrierChanged,
  });

  final String title;
  final double level;
  final double carrierHz;
  final Color accent;
  final List<Color> borderGradient;
  final bool isPlaying;
  final VoidCallback onToggleInstantPlay;
  final ValueChanged<double> onLevelChanged;
  final ValueChanged<double> onCarrierChanged;

  @override
  Widget build(BuildContext context) {
    final active = level > 0.01;
    final gradientColors = active
        ? borderGradient
        : borderGradient.map((c) => c.withValues(alpha: 0.35)).toList();

    return Container(
      padding: const EdgeInsets.all(2.4),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(20),
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: gradientColors,
        ),
        boxShadow: active
            ? [
                BoxShadow(
                  color: accent.withValues(alpha: 0.22),
                  blurRadius: 16,
                  spreadRadius: 0.5,
                ),
              ]
            : const [],
      ),
      child: Container(
        padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
        decoration: BoxDecoration(
          color: const Color(0xFF161B26),
          borderRadius: BorderRadius.circular(17.6),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Text(
                    title,
                    style: const TextStyle(
                      color: Colors.white,
                      fontWeight: FontWeight.w600,
                      fontSize: 15,
                    ),
                  ),
                ),
                Text(
                  active ? '${(level * 100).round()}%' : 'Off',
                  style: TextStyle(
                    color: active ? accent : Colors.white54,
                    fontWeight: FontWeight.w600,
                    fontSize: 14,
                  ),
                ),
                const SizedBox(width: 10),
                Material(
                  color: Colors.transparent,
                  child: InkWell(
                    onTap: onToggleInstantPlay,
                    borderRadius: BorderRadius.circular(20),
                    child: Ink(
                      width: 36,
                      height: 36,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: isPlaying
                            ? accent.withValues(alpha: 0.22)
                            : Colors.white.withValues(alpha: 0.08),
                        border: Border.all(
                          color: isPlaying ? accent : Colors.white24,
                          width: 1.3,
                        ),
                      ),
                      child: Icon(
                        isPlaying ? Icons.pause_rounded : Icons.play_arrow_rounded,
                        size: 20,
                        color: isPlaying ? accent : Colors.white,
                      ),
                    ),
                  ),
                ),
              ],
            ),
            SliderTheme(
              data: SliderTheme.of(context).copyWith(
                activeTrackColor: accent,
                inactiveTrackColor: Colors.white12,
                thumbColor: accent,
                overlayColor: accent.withValues(alpha: 0.16),
              ),
              child: Slider(
                value: level,
                min: 0.0,
                max: 1.0,
                onChanged: onLevelChanged,
              ),
            ),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                const Text(
                  'Carrier',
                  style: TextStyle(color: Colors.white60, fontSize: 13),
                ),
                Text(
                  '${carrierHz.round()} Hz',
                  style: const TextStyle(
                    color: Colors.white,
                    fontWeight: FontWeight.w600,
                    fontSize: 13,
                  ),
                ),
              ],
            ),
            SliderTheme(
              data: SliderTheme.of(context).copyWith(
                activeTrackColor: accent.withValues(alpha: 0.8),
                inactiveTrackColor: Colors.white12,
                thumbColor: Colors.white,
                overlayColor: accent.withValues(alpha: 0.14),
              ),
              child: Slider(
                value: carrierHz,
                min: 50.0,
                max: 300.0,
                divisions: 250,
                onChanged: onCarrierChanged,
              ),
            ),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final preset in const <(double, String)>[
                  (80.0, '80 Hz'),
                  (104.0, 'G#2 · 104 Hz'),
                  (110.0, '110 Hz'),
                  (147.0, 'D3 · 147 Hz'),
                  (174.0, '174 Hz'),
                ])
                  _PresetChip(
                    label: preset.$2,
                    selected: (carrierHz - preset.$1).abs() < 1.5,
                    color: accent,
                    onTap: () => onCarrierChanged(preset.$1),
                  ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _PresetChip extends StatelessWidget {
  const _PresetChip({
    required this.label,
    required this.selected,
    required this.color,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final Color color;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 180),
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
        decoration: BoxDecoration(
          color: selected ? color.withValues(alpha: 0.22) : const Color(0xFF1C222E),
          borderRadius: BorderRadius.circular(20),
          border: Border.all(
            color: selected ? color : Colors.white12,
          ),
        ),
        child: Text(
          label,
          style: TextStyle(
            color: selected ? color : Colors.white70,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }
}

class _CheckRow extends StatelessWidget {
  const _CheckRow({
    required this.label,
    required this.ok,
    required this.onFix,
    this.hint,
  });

  final String label;
  final bool ok;
  final VoidCallback onFix;
  final String? hint;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Padding(
            padding: const EdgeInsets.only(top: 1),
            child: Icon(
              ok ? Icons.check_circle_rounded : Icons.warning_amber_rounded,
              size: 20,
              color: ok ? const Color(0xFF56A878) : const Color(0xFFFFB74D),
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  label,
                  style: const TextStyle(fontSize: 14, color: Colors.white70),
                ),
                if (!ok && hint != null) ...[
                  const SizedBox(height: 2),
                  Text(
                    hint!,
                    style: const TextStyle(fontSize: 12, color: Colors.white54),
                  ),
                ],
              ],
            ),
          ),
          if (!ok)
            TextButton(
              onPressed: onFix,
              style: TextButton.styleFrom(
                padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
                minimumSize: Size.zero,
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
              ),
              child: const Text('Fix'),
            ),
        ],
      ),
    );
  }
}
