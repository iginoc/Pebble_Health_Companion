# Pebble Health Companion

An Android companion application for Pebble smartwatches to sync and display health data (steps, sleep, and heart rate).

## Features

- **Real-time Sync**: Receives health data from a Pebble watch app via PebbleKit.
- **Data Display**: Shows current steps, sleep duration (formatted in hours and minutes), and heart rate.
- **Persistent Storage**: Saves the last synced data using SharedPreferences for offline viewing.
- **Sync Progress**: Visual progress bar and status updates during data transfer.
- **Permission Handling**: Automatically requests necessary Bluetooth permissions on Android 12 (API 31) and above.

## Technical Details

- **Pebble App UUID**: `359b47c2-1ba9-11f1-b599-24b6fdfdf126`
- **Communication**: Uses `PebbleKit` for bidirectional communication.
- **Data Protocol**:
    - `KEY_UPLOAD_START (140)`: Signals the start of data transfer with the total number of records.
    - `KEY_DATA_LINE (220)`: Receives a CSV-formatted string containing `timestamp, steps, sleep_minutes, heart_rate`.
    - `KEY_UPLOAD_DONE (130)`: Signals the completion of the sync process.
    - `KEY_LAST_SENT (110)`: Sends the timestamp of the last successful sync back to the watch to request only new data.

## Requirements

- Android device with Bluetooth support.
- Pebble smartwatch with a compatible watchface/app installed.
- Minimum SDK: 24 (Android 7.0)

## Getting Started

1. Clone the repository.
2. Open the project in Android Studio.
3. Build and install the app on your Android device.
4. Ensure Bluetooth is enabled and your Pebble watch is connected via the Pebble/Rebble app.
5. Launch the app and tap "Ultimo Sync" or wait for the watch to initiate communication.

## License

[Add your license here, e.g., MIT]
