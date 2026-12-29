# Accessibility Statement

**Vortex800** is designed to make live vehicle telemetry clear, readable, and easy to operate across different lighting conditions and user needs.

## Built-In Accessibility Features

* **High-Contrast & Customizable Themes:** Includes a dedicated **Daylight High-Contrast** preset alongside **Silverado VFD Teal/Green**, **Amber Night**, **Midnight Carbon**, and full **HSV / Hex per-panel color overrides** so users with color-vision differences or glare sensitivity can dial in maximum legibility.
* **Spoken Voice Threshold Warnings:** Uses native Android **TextToSpeech (TTS)** with an audio tone fallback to announce high- and low-threshold breaches (such as overheating coolant or low battery voltage) aloud—reducing the need to take eyes off the road or read small numbers while driving.
* **Multi-Modal Visual Alerts:** Threshold breaches combine color shifts with explicit **`ALERT`** text badges and spoken announcements rather than relying on color alone.
* **Scalable Typography & Flexible Layouts:** Built with Jetpack Compose and Material 3 typography (`sp` units) that respect Android system font-size scaling, plus a drag-and-resize dashboard canvas allowing users to enlarge priority gauges in both Portrait and Landscape orientations.
* **Drive Mode Lock:** Prevents accidental panel drags or edits while driving, keeping touch targets predictable and distraction-free.

## Known Limitations & Ongoing Improvements

* Custom Canvas-drawn gauges (such as the Analog Dial and Sparkline Graph) provide visual representations of live sensor values alongside numeric text readouts; full TalkBack `contentDescription` semantics for every custom Canvas element are continually being refined.
* Drag-and-resize gestures in Edit Mode currently rely on pointer touch gestures; future updates aim to add step-based directional nudge controls inside the panel editor sheet for switch-access and keyboard navigation.

## Feedback & Accessibility Support

If you encounter an accessibility barrier or have suggestions to make **Vortex800** easier to read or navigate on your device, please open an issue on the [GitHub Issues](https://github.com) page with details about your Android version, screen size, and assistive technology setup.

