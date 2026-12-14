# Mock My GPS for Android · AMap edition

[简体中文](README-AMap.md) · [Original project](README-UPSTREAM.md) · [GPL-2.0](LICENSE.txt) · [Contributing](CONTRIBUTING.md) · [v2.5.3-amap.3](CHANGELOG.md)

Search for a place on AMap, fine-tune the pin, and use the result to test how an Android app responds to a change of location. This edition builds on Warren Bank’s [Android-Mock-Location](https://github.com/warren-bank/Android-Mock-Location/tree/142eb1b0262a3a17a34bc8266ca306c317e853b0).

The app uses Android’s standard mock location APIs. It runs without root, and Android marks the resulting locations as simulated. The AMap picker and setup screens use Simplified Chinese. The guide below pairs the controls with their English meanings.

## Try the offline checks

The [runner](examples/offline.py) compiles Java fixtures in a temporary directory without an Android SDK, device or AMap key. A synthetic offset should invert within 0.01 m. This tolerance describes the test function, not phone accuracy. Cancelling setup must leave positioning stopped, and a completed request may only be consumed once.

See [test instructions](CONTRIBUTING.md).

## Pick a test location

1. Open **完成首次设置** (Set up). Follow the prompts to select the app under Developer options, grant precise location access, and enable location services. The floating joystick needs overlay permission only when enabled.
2. Choose **在高德地图上选点** (Pick on AMap). Review the map service notice. You can also enter WGS84 coordinates on the main screen in `latitude, longitude` order.
3. Tap **搜索地名或地址** (Search places or addresses). Enter a name, such as `杭州西湖`, and tap **搜索** (Search). Include the city to distinguish places with the same name.
4. Select a result by its address. Tap or drag the map to adjust the pin. **使用这个位置** (Use this location) fills in the WGS84 coordinates and saves the selection.
5. Tap **开始定位** (Start) to begin a test or **停止定位** (Stop) to end it. During a test, **应用新位置** (Apply new location) applies a changed selection.

The picker displays both AMap GCJ-02 and WGS84 coordinates. It checks the conversion by projecting the result back onto the map. You can also save bookmarks, simulate a trip, or make small adjustments with the joystick.

## Build on Windows

Use **64-bit Windows, PowerShell, Git and Python 3.10+**. The build targets Android 15 (API 35) and requires Android 12 (API 31) or later on `arm64-v8a` or `armeabi-v7a`. The AMap edition uses the Python build script. The Gradle project retains the original upstream configuration.

### 1. Prepare the toolchain

```powershell
git clone https://github.com/lancer-1991/MockMyGpsAmap.git
Set-Location MockMyGpsAmap
python tools/bootstrap.py
New-Item -ItemType Directory -Force .dependencies, .local, .toolchain/keys | Out-Null
Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.8.6/gson-2.8.6.jar' -OutFile .dependencies/gson-2.8.6.jar
```

The bootstrap script verifies and unpacks JDK 17 and the Android tools inside the checkout. The build checks Gson and fetches the [pinned AMap SDK](tools/amap-sdk.lock.json) from Maven Central. The SDK includes the map, search and location libraries.

### 2. Configure your Android key

Run this once to generate a local debug certificate and print its SHA-1 fingerprint. Keep the same keystore for subsequent builds.

```powershell
$keytool = '.\.toolchain\jdk\jdk-17.0.2\bin\keytool.exe'
$keystore = '.\.toolchain\keys\locationlab-debug.jks'
if (-not (Test-Path -LiteralPath $keystore)) {
    & $keytool -genkeypair -keystore $keystore -storepass android -keypass android -alias locationlab -keyalg RSA -keysize 2048 -validity 3650 -dname 'CN=LocationLab Debug,O=Local Test,C=CN' -noprompt
}
& $keytool -list -v -keystore $keystore -storepass android -alias locationlab
```

Register an **Android** key for package `com.locationlab.fixedpoint` and the certificate SHA-1. Enable map and search access for your app. [AMap key setup](https://lbs.amap.com/api/android-sdk/guide/create-project/get-key)

Save the 32-character key locally when prompted. The build embeds the key in the APK, so use a key restricted to your package and signing certificate.

```powershell
Read-Host 'AMap Android key' | Set-Content -Encoding ascii .local/amap-key.txt
```

### 3. Build and install

```powershell
python tools/build_amap.py
& .\.toolchain\platform-tools\platform-tools\adb.exe install -r .\output\Mock-my-GPS-AMap-2.5.3-amap.3.apk
```

Run the install command with your test device connected and USB debugging authorized. An in-place update requires the same signing certificate as the installed app.

Each build runs 29 offline checks covering coordinate conversion, setup flow, search results and error handling. It also verifies APK signing, alignment, map assets and native libraries. The APK, SHA-256 checksum and build report are under `output/`. To verify live search, use a network-connected device with your registered key, search for a known landmark, and check that the selected result centers the map.

## Data and dependencies

The map loads after you accept the service notice. Submitting a search sends the query to AMap. The app stores the selected point on the device. Keep your local key, signing files, build output and diagnostic logs private. [AMap privacy policy](https://lbs.amap.com/pages/privacy/)

## Credits and license

This source distribution is based on **Android-Mock-Location** by [Warren Bank](https://github.com/warren-bank), tag `service/v02.05.03`. This edition adds the AMap picker, coordinate conversion, a setup guide and place search. See the [upstream revision](upstream-info.json) and [original documentation](README-UPSTREAM.md).

The application source is licensed under the [GNU General Public License v2](LICENSE.txt). The separately downloaded AMap SDK is subject to its [own terms](https://lbs.amap.com/).
