# Smart Remote — Android Studio starter project

A beginner-friendly native Android project using Kotlin + Jetpack Compose. It includes:
- Premium dark remote UI
- Android TV Remote service discovery over local Wi-Fi using Android NSD/mDNS
- Device list and connection state
- Remote command model and transport abstraction
- Bluetooth capability status placeholder

## Important scope / honest limitations
This is a working **UI + local service-discovery starter**, not yet a universal working TV remote.
Discovery does not pair with a TV or send remote commands. Android TV Remote Protocol v2 requires
a correct TLS pairing/authentication and protobuf message implementation. This project deliberately
keeps that protocol behind `RemoteTransport` rather than pretending a raw socket or Bluetooth
connection can control every TV.

Bluetooth HID is also not implemented in this starter. Android phones cannot assume they can
become a generic Bluetooth keyboard/mouse on every Android version/device, and Android TV support
varies. Add and test that module separately on real hardware.

## Open in Android Studio
1. Install Android Studio (current stable) and Android SDK 35.
2. Extract this ZIP.
3. Android Studio → Open → select the `SmartRemote` folder.
4. Allow Gradle sync. Use JDK 17.
5. Run on an Android phone (API 26+).

No Gradle wrapper is included. Android Studio can use its configured Gradle installation;
alternatively run `gradle wrapper` from the project root if Gradle is installed.

## How discovery works
The app browses `_androidtvremote2._tcp.` using `NsdManager`. Some TV models/firmware may not
advertise this service or may use different behavior. Discovery results are not proof that
pairing/control is available.

## Next engineering step
Implement `AndroidTvRemoteTransport` with:
- service resolution and endpoint handling
- protocol v2 TLS setup
- pairing flow and TV-displayed PIN verification
- protocol-defined authentication/certificate handling
- protobuf framing and key-event messages
Test against multiple Google TV / Android TV models and firmware versions.

Never bypass TV pairing approval. Keep credentials local and protect them with Android Keystore.
