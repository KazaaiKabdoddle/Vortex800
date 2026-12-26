# Vortex800

**Android OBD-II Diagnostic Dashboard**

Vortex800 is an automotive diagnostic application designed to provide a clear, instrument-cluster-style dashboard for supported OBD-II adapters and vehicle controllers.

## Features

- Engine RPM gauge and dashboard instrumentation
- OBD-II adapter connectivity
- SAE J1850 VPW communication support
- GM enhanced diagnostics using Mode $22 PIDs
- Supported engine data monitoring
- CSV diagnostic data logging
- Voice alerts
- Portrait and landscape layouts
- Automotive-focused interface designed for readability

## Development Goals

- Maintain reliable OBD-II communication.
- Display actual diagnostic data rather than fabricated readings.
- Preserve working diagnostic functions when updating the interface.
- Improve gauge accuracy and readability.
- Handle unsupported PIDs and communication failures safely.

## Requirements

- Android device
- Compatible OBD-II adapter
- Supported vehicle or controller
- Android Studio for development

## Build Instructions

1. Clone or download this repository.
2. Open the project root in Android Studio.
3. Allow Gradle synchronization to complete.
4. Connect a compatible Android device.
5. Build and run the application.

## Testing

Compatibility depends on the vehicle controller, adapter, communication protocol, and supported diagnostic parameters.

Features must be tested with appropriate hardware before being considered verified. A successful software build alone does not establish diagnostic accuracy.

## Safety

Use the application responsibly. Do not operate the dashboard while driving, and exercise appropriate caution when performing automotive diagnostic work.

## Project Status

Under active development.

## License

No license has been specified. All rights are reserved unless a license is added.
