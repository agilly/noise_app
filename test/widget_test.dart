import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:noiseapp/main.dart';

void main() {
  testWidgets('Noise screen renders center play button and 3 corner buttons',
      (WidgetTester tester) async {
    await tester.pumpWidget(const NoiseApp());

    expect(find.byIcon(Icons.play_arrow_rounded), findsOneWidget);
    expect(find.byTooltip('Settings'), findsOneWidget);
    expect(find.byTooltip('Alarm'), findsOneWidget);
    expect(find.byTooltip('Countdown'), findsOneWidget);
    expect(find.text('Brown Noise'), findsOneWidget);
  });
}
