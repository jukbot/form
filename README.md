# FORM Body Scanner Kiosk (Android)

แอปพลิเคชัน Android Kiosk สำหรับเครื่องวัดองค์ประกอบร่างกาย FORM (รองรับ ZC-356, Raspberry Pi 5 และบอร์ด Android 11+ ทั่วไป)

- Application ID คือ `app.form.kiosk` (`versionCode` `2`, `versionName` `0.2.0`)
- Main Activity คือ `app.form.kiosk/app.form.MainActivity` รองรับแนวตั้ง โหมด `HOME` launcher, Android LockTask Mode (`DevicePolicyManager`) และ USB Host
- รองรับ `minSdk 30` (Android 11), `targetSdk 35`, `compileSdk 37.1` (Android 37 minor `1`), ABI `arm64-v8a` และภาษา `th` กับ `en`
- รหัสผ่านผู้ดูแลระบบเริ่มต้นคือ `0000` (เปลี่ยนเป็น 4 ถึง 8 หลักได้ในหน้าตั้งค่า)

## โครงสร้างโมดูลและฮาร์ดแวร์

โปรเจกต์แบ่งออกเป็น **3 โมดูลหลัก** แบบแยกชั้นชัดเจน (`:app` -> `:core-hal` -> `:core-model`)

```mermaid
flowchart TB
    subgraph APP["📱 :app — Android Application"]
        direction LR
        UI["🖥️ Compose UI\nkiosk · admin · kit · harness"]
        CTRL["🔄 Controllers\nScanSession · KioskFlow · Admin"]
        KIOSK["🛡️ Kiosk & Power\nLockTask · Watchdog · IdlePower"]
        DATA["🔒 Storage & Report\nRoom+SQLCipher · PDF/58mm · Audio"]

        UI --> CTRL
        CTRL --> KIOSK
        CTRL --> DATA
    end

    subgraph HAL["🔌 :core-hal — Hardware Abstraction (Library + JNI)"]
        direction LR
        SCALE["⚖️ Scale\nA70ScaleDevice"]
        BIA["🧬 8-Point BIA\nBmh05108Device"]
        PRINTER["🧾 Printers\n58mm · USB IPP · LAN A4"]
        SERIAL["🧵 Serial & Discovery\nManagedSerialPort · Discovery · form_serial.c"]

        SCALE --> SERIAL
        BIA --> SERIAL
        PRINTER --> SERIAL
    end

    subgraph MODEL["🧠 :core-model — Pure Kotlin JVM (Zero Android Deps)"]
        direction LR
        DOMAIN["📐 Domain & Rules\nCanonicalScan · ScanEvaluator · PlausibilityGuard\nGuidanceEngine · ScanRepository · UnitFormatter"]
    end

    subgraph HW["🛠️ Physical Hardware & Android OS"]
        direction LR
        HW_UART["🔌 UART / USB-Serial\nScale · BIA · 58mm"]
        HW_A4["🖨️ A4 Printers\nUSB IPP · LAN"]
        HW_OS["🤖 Android OS\nDevicePolicyManager · /dev/watchdog"]
    end

    CTRL --> SCALE
    CTRL --> BIA
    DATA --> PRINTER
    KIOSK --> HW_OS

    APP -.->|uses| MODEL
    HAL -.->|api| MODEL

    SERIAL --> HW_UART
    PRINTER --> HW_A4

    classDef appBox fill:#EFF6FF,stroke:#93C5FD,stroke-width:2px,color:#1E3A8A
    classDef appNode fill:#FFFFFF,stroke:#60A5FA,stroke-width:1.5px,color:#1E293B
    classDef halBox fill:#FFFBEB,stroke:#FCD34D,stroke-width:2px,color:#78350F
    classDef halNode fill:#FFFFFF,stroke:#F59E0B,stroke-width:1.5px,color:#1E293B
    classDef modelBox fill:#ECFDF5,stroke:#6EE7B7,stroke-width:2px,color:#065F46
    classDef modelNode fill:#FFFFFF,stroke:#10B981,stroke-width:1.5px,color:#1E293B
    classDef hwBox fill:#F8FAFC,stroke:#CBD5E1,stroke-width:2px,color:#334155
    classDef hwNode fill:#FFFFFF,stroke:#94A3B8,stroke-width:1.5px,color:#1E293B

    class APP appBox
    class UI,CTRL,KIOSK,DATA appNode
    class HAL halBox
    class SCALE,BIA,PRINTER,SERIAL halNode
    class MODEL modelBox
    class DOMAIN modelNode
    class HW hwBox
    class HW_UART,HW_A4,HW_OS hwNode
```

- `:app` รวมหน้าจอ Jetpack Compose, ฐานข้อมูล Room ที่เข้ารหัสด้วย SQLCipher, ตัวควบคุมเซสชัน งานพิมพ์ รายงาน การจัดการพลังงาน, Android LockTask Mode (`DevicePolicyManager`) และ Freeze Watchdog มาตรฐาน Android
- `:core-hal` รวมคลาสเชื่อมต่อฮาร์ดแวร์, `SerialPortDiscovery` (ตรวจจับพอร์ตอัตโนมัติ `/dev/ttyUSB*`, `ttyAMA*`, `ttyACM*`, `ttyS*`) และไดรเวอร์ C/JNI สำหรับพอร์ตซีเรียล (`form_serial.c`)
- `:core-model` รวมโมเดลข้อมูลและตรรกะคำนวณองค์ประกอบร่างกายบน Kotlin JVM (ไม่ผูกติด Android Framework)

พอร์ตฮาร์ดแวร์ที่ใช้งานบนเครื่อง ZC-356

- เครื่องชั่งน้ำหนัก (`A70ScaleDevice`) เชื่อมต่อที่ `/dev/ttyS9` (`19200` baud)
- โมดูล BIA 8 จุด (`Bmh05108Device`) เชื่อมต่อที่ `/dev/ttyS7` (`38400` baud)
- เครื่องพิมพ์สลิป 58 mm (`EscPos58mmPrinter`) เชื่อมต่อที่ `/dev/ttyS5`
- เครื่องพิมพ์รายงาน A4 (`UsbIppA4Printer`) เชื่อมต่อผ่าน USB IPP และรองรับ Android `PrintManager` เป็นตัวสำรอง

## สภาพแวดล้อมและเวอร์ชันปัจจุบัน

- **JDK:** JDK 17+ (target bytecode `Java 17`, รัน Gradle ได้ทั้ง JDK 17–25)
- **Android SDK:** `ANDROID_HOME=/opt/homebrew/share/android-commandlinetools` พร้อม `platform-tools` (`adb`), `compileSdk 37.1`, Build Tools `37.0.0`, NDK `29.0.14206865` และ CMake `3.31.6`
- **Build Toolchain:** Gradle `9.9.3` (`./gradlew`), AGP `9.5.3`, Kotlin `2.5.0`, KSP `2.3.15`
- **Core Libraries:** Jetpack Compose BOM `2026.12.00`, Coroutines `1.11.0`, Kotlinx Serialization `1.13.0`, Core KTX `1.19.1`, Lifecycle `2.11.1`, Activity Compose `1.13.0`, Room `2.8.5`, SQLCipher `4.21.0`, SQLite `2.7.1`, Zip4j `2.11.6`
- **Testing:** JUnit `6.1.3`, JUnit 4 `4.13.2`, Robolectric `4.18.1`

หากยังไม่ได้ตั้งค่าตัวแปรสภาพแวดล้อมใน shell ให้ตั้งค่าก่อนรันคำสั่ง `./gradlew`

```bash
cd android
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
```

## การรัน Unit Tests

รันชุดทดสอบของทุกโมดูลด้วยคำสั่งนี้

```bash
./gradlew test --console=plain
```

หากต้องการรันแยกทีละโมดูล ใช้คำสั่งด้านล่าง

```bash
./gradlew :core-model:test :core-hal:testDebugUnitTest :app:testDebugUnitTest --console=plain
```

## การ Build APK

### Debug APK

บิลด์แบบ Debug จะไม่เปิดใช้งานบอร์ดฮาร์ดแวร์ watchdog (`BoardWatchdogController` ตรวจ `!BuildConfig.DEBUG`) จึงสามารถสั่งติดตั้งทับหรือปิดแอปผ่าน ADB ได้โดยไม่ทำให้เครื่อง ZC-356 รีบูต

```bash
./gradlew :app:assembleDebug --console=plain
```

ไฟล์ที่ได้จะอยู่ที่ `app/build/outputs/apk/debug/app-debug.apk`

### Release APK (เซ็นด้วย Keystore จริง)

บิลด์แบบ Release เปิดใช้งาน R8 minification (`isMinifyEnabled = true`) และการตัดทรัพยากรที่ไม่ได้ใช้ (`isShrinkResources = true`)

คำเตือนก่อนตั้งค่า keystore ห้าม commit ไฟล์ `.jks`, `.keystore` หรือ `keystore.properties` เข้า git (ไฟล์เหล่านี้ถูกกันไว้ใน `.gitignore` แล้ว)

ตั้งค่าตัวแปรสำหรับเซ็นไฟล์ผ่าน environment variable หรือ Gradle properties (`-P...` หรือ `~/.gradle/gradle.properties`) ให้ครบทั้ง 4 ค่า แล้วสั่ง build

```bash
export FORM_RELEASE_STORE_FILE=/path/to/form-release.jks
export FORM_RELEASE_STORE_PASSWORD='your-store-password'
export FORM_RELEASE_KEY_ALIAS='your-key-alias'
export FORM_RELEASE_KEY_PASSWORD='your-key-password'
./gradlew :app:assembleRelease --console=plain
```

ไฟล์ที่ได้จากการ build Release มี 3 รายการ

- ไฟล์ APK อยู่ที่ `app/build/outputs/apk/release/app-release.apk`
- ไฟล์ R8 mapping อยู่ที่ `app/build/outputs/mapping/release/mapping.txt`
- ไฟล์ native debug symbols อยู่ที่ `app/build/outputs/native-debug-symbols/release/native-debug-symbols.zip`

### Release APK (ทดสอบภายในโดยไม่ใช้ Keystore จริง)

โดยค่าเริ่มต้น `:app:assembleRelease` จะล้มเหลวหากไม่มีค่า signing ของ Release เพื่อป้องกันการปล่อยแอปที่เซ็นด้วย debug key หากต้องการทดสอบ build Release บนเครื่องพัฒนา ให้ส่ง flag `-PallowDebugReleaseSigning=true`

คำเตือนก่อนติดตั้งบิลด์ Release ลงเครื่องจริง บิลด์ Release จะเปิดการทำงานของ Android Freeze Watchdog (เช็ก UI thread ทุก 5 วินาที และกู้คืนเมื่อค้างเกิน 30 วินาที และพักอัตโนมัติเมื่อแอปอยู่เบื้องหลัง) หากกำลังซ่อมบำรุงสามารถเปิด **โหมดซ่อมบำรุง (Maintenance Mode)** ในหน้า Admin ได้ทันที

```bash
./gradlew :app:assembleRelease -PallowDebugReleaseSigning=true --console=plain
```

## การใช้สคริปต์ install-debug.sh

สคริปต์ `install-debug.sh` ใช้ติดตั้ง `app-debug.apk` ลงเครื่อง Android แล้วเปิดแอปอัตโนมัติ โดยสคริปต์จะเพิ่ม `platform-tools` ของ Homebrew เข้า `PATH` ค้นหาเครื่องที่เชื่อมต่ออยู่ ติดตั้งด้วย `adb install -r -d` สั่ง `am force-stop app.form.kiosk` แล้วเปิด `app.form.kiosk/app.form.MainActivity`

1. ติดตั้งไฟล์ `app-debug.apk` ที่มีอยู่แล้วลงเครื่องเดียวที่ต่ออยู่

```bash
./install-debug.sh
```

2. Build ไฟล์ `app-debug.apk` ใหม่ก่อนแล้วติดตั้งและเปิดแอป (ใช้ `--build` หรือ `-b`)

```bash
./install-debug.sh --build
```

3. ระบุ serial หรือ IP ของเครื่องเป้าหมาย (จำเป็นเมื่อต่อไว้หลายเครื่อง เช่น มี Emulator เปิดอยู่พร้อมกัน)

```bash
./install-debug.sh --build 192.168.1.144:5555
```

หาก build ไว้แล้วและต้องการแค่ติดตั้งซ้ำ ให้ตัด `--build` ออก

```bash
./install-debug.sh 192.168.1.144:5555
```

## การเชื่อมต่อ Remote ADB และติดตั้งขึ้นเครื่องจริง

Mac และเครื่อง ZC-356 ต้องอยู่ในเครือข่าย Wi-Fi หรือ LAN เดียวกันก่อนเริ่มเชื่อมต่อ

1. กรณีเครื่อง ZC-356 ยังไม่ได้เปิด ADB ผ่านเครือข่าย ให้ต่อสาย USB แล้วเปิดพอร์ต `5555` จากนั้นถอดสาย USB ได้

```bash
adb tcpip 5555
```

2. ตรวจสอบการเข้าถึงเครือข่ายและเชื่อมต่อ Remote ADB (ตัวอย่างใช้ IP `192.168.1.144`)

```bash
ping -c 2 <device-ip>
adb connect <device-ip>:5555
adb devices -l
```

3. ติดตั้ง Debug APK ขึ้นเครื่องจริงผ่านสคริปต์

```bash
./install-debug.sh --build <device-ip>:5555
```

4. ติดตั้ง Release APK ขึ้นเครื่องจริงผ่าน Remote ADB

```bash
adb -s <device-ip>:5555 install -r -d app/build/outputs/apk/release/app-release.apk
adb -s <device-ip>:5555 shell am force-stop app.form.kiosk
adb -s <device-ip>:5555 shell am start -n app.form.kiosk/app.form.MainActivity
```

*(หมายเหตุ: หากต้องการเปิดใช้ Android LockTask Mode + Device Owner Watchdog Reboot แบบมาตรฐานบนเครื่องใหม่ ให้รันครั้งเดียวหลังติดตั้ง: `adb -s <device-ip>:5555 shell dpm set-device-owner app.form.kiosk/app.form.power.FormDeviceAdminReceiver`)*

5. กรณีสลับระหว่าง Debug และ Release APK แล้วเจอ error `INSTALL_FAILED_UPDATE_INCOMPATIBLE`

คำเตือนก่อนรัน คำสั่ง `adb uninstall` จะลบฐานข้อมูล Room และประวัติการวัดทั้งหมดในเครื่อง

```bash
adb -s <device-ip>:5555 uninstall app.form.kiosk
adb -s <device-ip>:5555 install app/build/outputs/apk/release/app-release.apk
```

คำสั่ง ADB อื่นที่ใช้บ่อย

```bash
# ดู log ของแอปแบบเรียลไทม์
adb -s <device-ip>:5555 logcat --pid=$(adb -s <device-ip>:5555 shell pidof app.form.kiosk)

# ตัดการเชื่อมต่อ Remote ADB
adb disconnect <device-ip>:5555
```

## การแก้ปัญหาที่พบบ่อย

- ขึ้น `No route to host` หรือ `Connection refused` ให้เช็กด้วย `ping <device-ip>` ว่าอยู่ subnet เดียวกันและ IP จาก DHCP ยังเป็นเลขเดิม หากเครื่องรีบูตแล้วพอร์ต `5555` ปิดไป ให้ต่อสาย USB และรัน `adb tcpip 5555` ใหม่
- ขึ้นแจ้งว่าพบหลายเครื่องเชื่อมต่ออยู่ ให้ส่ง `<device-ip>:5555` เป็นอาร์กิวเมนต์ต่อท้าย `./install-debug.sh` หรือใส่ `-s <device-ip>:5555` หน้าคำสั่ง `adb`
- บิลด์ Release ขึ้น `Release signing config is missing` ให้ export ตัวแปร `FORM_RELEASE_STORE_FILE`, `FORM_RELEASE_STORE_PASSWORD`, `FORM_RELEASE_KEY_ALIAS` และ `FORM_RELEASE_KEY_PASSWORD` ให้ครบ หรือใส่ `-PallowDebugReleaseSigning=true` สำหรับทดสอบภายในเครื่อง
