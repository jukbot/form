# FORM Body Scanner Kiosk (Android)

แอปพลิเคชัน Android Kiosk สำหรับเครื่องวัดองค์ประกอบร่างกาย FORM (รองรับ ZC-356 / RK3566, Raspberry Pi 5 และบอร์ด Android 11+ ทั่วไป)

- **Application ID:** `app.form.kiosk` (`versionCode` `4`, `versionName` `1.0.2`)
- **Main Activity:** `app.form.kiosk/app.form.MainActivity` — แนวตั้ง, โหมด `HOME` launcher, Android LockTask Mode (`DevicePolicyManager`), USB Host และป้องกัน Activity recreate เมื่อเสียบ/ถอด USB (`android:configChanges`)
- **Target & Packaging:** `minSdk 30` (Android 11), `targetSdk 35`, `compileSdk 37.1`, ABI `arm64-v8a` เท่านั้น, ภาษา `th` และ `en`, ขนาด Release APK **`9.13 MiB` (`9.57 MB`)** (ไม่บีบอัด DEX/JNI เพื่อ zero-copy `mmap` รวมเสียงบรรยาย 42 ไฟล์แล้ว)
- **Codebase & Quality:** 115 ไฟล์ Kotlin (`~31.5K LOC`, ไม่มีไฟล์ใดทั้งโปรเจกต์เกิน `922` บรรทัด และไม่มีไฟล์ UI เกิน `858` บรรทัด), Unit Tests ผ่านครบ **`115/115`** (`:core-model` 10 · `:core-hal` 23 · `:app` 82)
- **Audio & Voice-Over:** เสียงบรรยาย 2 ภาษา ไทย/อังกฤษ (21 คลิปต่อภาษา, AAC M4A คุณภาพสูงสุด True VBR `q=127`) แยกช่องเล่นซ้อนกับเสียง BGM, Alert, Feedback และ Effect ได้ เปิด/ปิดและทดสอบได้ในหน้า Admin
- **Admin PIN เริ่มต้น:** `0000` (เปลี่ยนเป็น 4–8 หลักได้ในหน้าตั้งค่า, แตะโลโก้ FORM 6 ครั้งภายใน 3 วินาทีเพื่อเข้าหน้า Admin)

## โครงสร้างโมดูลและฮาร์ดแวร์

โปรเจกต์แบ่งออกเป็น **3 โมดูลหลัก** แบบแยกชั้นชัดเจน (`:app` -> `:core-hal` -> `:core-model`)

```mermaid
flowchart TB
    subgraph APP["📱 :app — Android Application (91 Kotlin files)"]
        direction LR
        UI["🖥️ Compose UI\nkiosk · admin · kit · harness"]
        CTRL["🔄 Controllers\nKioskFlow · KioskHistory\nScanSession · Persistence · Admin"]
        KIOSK["🛡️ Kiosk & Power\nLockTask · Watchdog · IdlePower"]
        DATA["🔒 Storage & Report\nRoom+SQLCipher · ReportPipeline\nAudio & VoiceOver"]

        UI --> CTRL
        CTRL --> KIOSK
        CTRL --> DATA
    end

    subgraph HAL["🔌 :core-hal — Hardware Abstraction (16 Kotlin + JNI)"]
        direction LR
        SCALE["⚖️ Scale\nA70ScaleDevice"]
        BIA["🧬 8-Point BIA\nBmh05108Device"]
        PRINTER["🧾 Printers\n58mm · USB IPP · LAN A4"]
        SERIAL["🧵 Serial & Discovery\nManagedSerialPort · Discovery · form_serial.c"]

        SCALE --> SERIAL
        BIA --> SERIAL
        PRINTER --> SERIAL
    end

    subgraph MODEL["🧠 :core-model — Pure Kotlin JVM (8 Kotlin files)"]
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

- **`:app`** — หน้าจอ Jetpack Compose (แยกโมดูลย่อยชัดเจน `kiosk/`, `admin/`, `kit/` รวมถึง `FormSplitButton.kt`), ฐานข้อมูล Room เข้ารหัสด้วย SQLCipher, ตัวควบคุมเซสชัน (`KioskFlowController` + `KioskHistoryCoordinator`, `ScanSessionController` + `ScanSessionModels` + `ScanPersistenceCoordinator`, `AdminController`), ระบบเสียงบรรยาย/เอฟเฟกต์/BGM, ระบบรายงาน `ReportPipeline` (แยก `ReportLayoutModels`, `A4ReportModelBuilder`, `ThermalSlipModelBuilder` และซ่อน `ReportPrintCoordinator` ภายใน), จัดการพลังงาน, Android LockTask Mode และ Freeze Watchdog
- **`:core-hal`** — คลาสเชื่อมต่อฮาร์ดแวร์ (`ScaleDevice`, `BiaDevice` พร้อม `cachedFirmwareVersion`, `ReportPrinter`), `SerialPortDiscovery` (ตรวจจับพอร์ตอัตโนมัติ `/dev/ttyUSB*`, `ttyAMA*`, `ttyACM*`, `ttyS*`) และไดรเวอร์ C/JNI สำหรับพอร์ตซีเรียล (`form_serial.c`, คอมไพล์เฉพาะ `arm64-v8a`)
- **`:core-model`** — โมเดลข้อมูลและตรรกะคำนวณองค์ประกอบร่างกายบน Kotlin JVM (ไม่ผูกติด Android Framework)

### จุดเด่นด้านสถาปัตยกรรมและประสิทธิภาพ (`v1.0.2`)

- **Unified Kiosk UI State & Isolated Session Persistence:** `KioskFlowController` รวม state เป็น `KioskUiState` เดียว (ไม่เก็บ shadow flag) และแยก `KioskHistoryCoordinator` ออกมาโดยเฉพาะ; `ScanSessionController` แยกโมเดลไป `ScanSessionModels` และแยก mutex-guarded DB commit / phone-rebind recalc ไป `internal ScanPersistenceCoordinator` พร้อมแยก `StateFlow` ความถี่สูง (`liveWeightKg`, BIA progress) ไม่ให้เกิด recomposition ทั้งหน้าจอระหว่างชั่งและสแกน
- **Deep ReportPipeline & Focused Builders:** รวมการประกอบ metadata, เรนเดอร์ A4 PDF 2 หน้า / สลิป 58 mm, preview PDF bitmap cache และ `internal ReportPrintCoordinator` ไว้หลังอินเทอร์เฟซเดียว โดยแยก data schema (`ReportLayoutModels`), `A4ReportModelBuilder` และ `ThermalSlipModelBuilder` ออกจากกันชัดเจน
- **Narrow Admin Boundary & Modular UI:** `AdminController` โฟกัสเฉพาะโดเมน/ฮาร์ดแวร์/DB โดยย้าย OS/Activity callbacks (เสียง, power tier, SAF, settings) ไปไว้ใน `AdminHostIntents` และแยกไฟล์ UI ขนาดใหญ่ทั้งหมดออกเป็นโมดูลย่อย (`KioskWeighingScreen`, `KioskBiaScanScreen`, `KioskBiaPostureCanvas`, `AdminCloudTab`, `AdminDataTab`, `AdminBackupDialogs`, `AdminGeneralTabs`, `AdminPortControls`, `AdminDiagnosticsCards`, `FormSplitButton`)
- **Batched SQLCipher Operations:** `RoomScanRepository` ลบหลายรายการแบบ single transaction (`129.3 ms -> 14.6 ms` พร้อมลบไฟล์ PDF แบบรวมครั้งเดียว) และ preload โปรไฟล์ผู้ใช้ก่อน `importBackup` (`616.2 ms -> 519.4 ms`)

### พอร์ตฮาร์ดแวร์เริ่มต้นบน ZC-356

- เครื่องชั่งน้ำหนัก (`A70ScaleDevice`): `/dev/ttyS9` (`19200` baud)
- โมดูล BIA 8 จุด (`Bmh05108Device`): `/dev/ttyS7` (`38400` baud)
- เครื่องพิมพ์สลิป 58 mm (`EscPos58mmPrinter`): `/dev/ttyS5`
- เครื่องพิมพ์รายงาน A4 (`UsbIppA4Printer` / `LanA4Printer`): USB IPP, LAN IPP/RAW TCP และ Android `PrintManager` เป็นตัวสำรอง

## สภาพแวดล้อมและ Toolchain

- **JDK:** JDK 17+ (target bytecode `Java 17`, รัน Gradle ได้ทั้ง JDK 17–25)
- **Android SDK:** `ANDROID_HOME=/opt/homebrew/share/android-commandlinetools` พร้อม `platform-tools` (`adb`), `compileSdk 37.1`, Build Tools `37.0.0`, NDK `29.0.14206865`, CMake `3.31.6`
- **Build Toolchain:** Gradle `9.9.3` (`./gradlew`), AGP `9.5.3`, Kotlin `2.5.0`, KSP `2.3.15`
- **Core Libraries:** Jetpack Compose BOM `2026.12.00`, Coroutines `1.11.0`, Kotlinx Serialization `1.13.0`, Core KTX `1.19.1`, Lifecycle `2.11.1`, Activity Compose `1.13.0`, Room `2.8.5`, SQLCipher `4.21.0`, SQLite `2.7.1`, Zip4j `2.11.6`
- **Testing:** JUnit `6.1.3`, JUnit 4 `4.13.2`, Robolectric `4.18.1`

ตั้งค่าตัวแปรสภาพแวดล้อมก่อนรัน Gradle (หากยังไม่ได้ตั้งใน shell):

```bash
cd android
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
```

## การรัน Unit Tests

ชุดทดสอบปัจจุบันผ่านครบ **115/115 tests** (`:core-model` 10 · `:core-hal` 23 · `:app` 82):

```bash
# รันชุดทดสอบทุกโมดูล
./gradlew test --console=plain

# หรือระบุโมดูล
./gradlew :core-model:test :core-hal:testDebugUnitTest :app:testDebugUnitTest --console=plain
```

## การ Build Production Release APK

บิลด์ Release ปรับแต่งให้เล็กและลื่นสำหรับ Kiosk โดยเฉพาะ:
- เปิด R8 minification (`isMinifyEnabled = true`) + resource shrinking (`isShrinkResources = true`)
- ไม่บีบอัด `classes.dex` และ `jniLibs` (`useLegacyPackaging = false`) เพื่อให้ Android 11+ ทำ zero-copy `mmap` ตรงจาก APK (เปิดแอปไวขึ้นและลด dirty RAM) พร้อมเปิด `android:largeHeap="true"` (เพดาน heap 512 MB ลด GC pause ช่วงเรนเดอร์ PDF/Compose)
- ปิด Compose `includeSourceInformation` และ `includeTraceMarkers` เพื่อลดขนาด DEX และ overhead ตอน recompose
- ตัด `Log.v` / `Log.d` และ `Intrinsics.checkNotNull*` ใน Release ผ่าน `proguard-rules.pro` (เก็บ `Log.i` / `Log.w` / `Log.e` ไว้ดูปัญหาหน้างาน)

> **คำเตือนเรื่อง Keystore:** ห้าม commit ไฟล์ `.jks`, `.keystore` หรือ `keystore.properties` เข้า git (กันไว้ใน `.gitignore` แล้ว)

ตั้งค่า signing ผ่าน environment variable หรือ `~/.gradle/gradle.properties` ให้ครบทั้ง 4 ค่า แล้วสั่ง build:

```bash
export FORM_RELEASE_STORE_FILE=/path/to/form-release.jks
export FORM_RELEASE_STORE_PASSWORD='your-store-password'
export FORM_RELEASE_KEY_ALIAS='your-key-alias'
export FORM_RELEASE_KEY_PASSWORD='your-key-password'
./gradlew :app:assembleRelease --console=plain
```

ผลลัพธ์ที่ได้จากการ build Release:
- APK: `app/build/outputs/apk/release/app-release.apk`
- R8 Mapping: `app/build/outputs/mapping/release/mapping.txt`
- Native Debug Symbols: `app/build/outputs/native-debug-symbols/release/native-debug-symbols.zip`

*(กรณีทดสอบ build Release ภายในเครื่องโดยยังไม่ได้ตั้งค่า keystore สามารถส่ง `-PallowDebugReleaseSigning=true` ต่อท้ายได้)*

## การติดตั้ง Production Release ขึ้นเครื่องจริง (ADB)

Mac และเครื่อง ZC-356 ต้องอยู่ในเครือข่าย Wi-Fi/LAN เดียวกัน (หรือต่อสาย USB ตรง)

### วิธีที่ 1: ใช้สคริปต์ `install-release.sh` (แนะนำ)

สคริปต์จะ build Release APK, เชื่อมต่อ ADB (รองรับระบุ IP), ติดตั้ง (`adb install -r -d`), บังคับ AOT compile (`-m speed`) และเปิดแอปอัตโนมัติในคำสั่งเดียว:

```bash
# Build + ติดตั้ง + AOT Compile ลงเครื่องเดียวที่ต่ออยู่
./install-release.sh

# ระบุ IP เครื่องปลายทางผ่าน Remote ADB (เชื่อมต่อให้อัตโนมัติ)
./install-release.sh 192.168.1.144:5555

# กรณี build ไว้แล้วและต้องการลงหลายเครื่องโดยไม่ build ซ้ำ
./install-release.sh --no-build 192.168.1.144:5555
```

### วิธีที่ 2: รันคำสั่ง ADB ด้วยตนเอง

1. **เชื่อมต่อ Remote ADB** (ถ้าเครื่องยังไม่เปิดพอร์ต `5555` ให้เสียบ USB แล้วรัน `adb tcpip 5555` ก่อนหนึ่งครั้ง)

```bash
ping -c 2 <device-ip>
adb connect <device-ip>:5555
adb devices -l
```

2. **ติดตั้ง Release APK, บังคับ AOT Compile และเปิดแอป**

```bash
adb -s <device-ip>:5555 install -r -d app/build/outputs/apk/release/app-release.apk
adb -s <device-ip>:5555 shell cmd package compile -m speed -f app.form.kiosk
adb -s <device-ip>:5555 shell am force-stop app.form.kiosk
adb -s <device-ip>:5555 shell am start -n app.form.kiosk/app.form.MainActivity
```

> คำสั่ง `cmd package compile -m speed -f app.form.kiosk` จะบังคับให้ ART แปลง bytecode เป็น native code ทันทีหลังติดตั้ง ช่วยให้แอปทำงานลื่น 60 fps ตั้งแต่วินาทีแรกที่เปิดบน RK3566

3. **ตั้งค่า Device Owner (ทำครั้งเดียวบนเครื่องใหม่)** เพื่อเปิด Android LockTask Mode และ Freeze Watchdog Reboot แบบมาตรฐาน

```bash
adb -s <device-ip>:5555 shell dpm set-device-owner app.form.kiosk/app.form.power.FormDeviceAdminReceiver
```

> **หมายเหตุเรื่อง Freeze Watchdog:** บิลด์ Release จะเปิดการทำงานของ Android Freeze Watchdog (เช็ก UI thread ทุก 5 วินาที กู้คืนเมื่อค้างเกิน 30 วินาที และพักอัตโนมัติเมื่อแอปอยู่เบื้องหลัง) หากกำลังซ่อมบำรุงสามารถเปิด **โหมดซ่อมบำรุง (Maintenance Mode)** ในหน้า Admin ได้ทันที

4. **กรณีติดตั้งทับไม่สำเร็จเพราะคีย์เซ็นต่างกัน (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`)**

> คำเตือน: `adb uninstall` จะลบฐานข้อมูล Room และประวัติการวัดทั้งหมดในเครื่อง (ควรสำรองข้อมูลผ่านหน้า Admin ก่อน)

```bash
adb -s <device-ip>:5555 uninstall app.form.kiosk
adb -s <device-ip>:5555 install app/build/outputs/apk/release/app-release.apk
adb -s <device-ip>:5555 shell cmd package compile -m speed -f app.form.kiosk
```

### คำสั่ง ADB ที่ใช้บ่อย

```bash
# ดู log ของแอปแบบเรียลไทม์
adb -s <device-ip>:5555 logcat --pid=$(adb -s <device-ip>:5555 shell pidof app.form.kiosk)

# ตัดการเชื่อมต่อ Remote ADB
adb disconnect <device-ip>:5555
```

## การแก้ปัญหาที่พบบ่อย

- **`No route to host` / `Connection refused`:** เช็กด้วย `ping <device-ip>` ว่าอยู่ subnet เดียวกันและ IP จาก DHCP ไม่เปลี่ยน หากเครื่องรีบูตแล้วพอร์ต `5555` ปิด ให้ต่อสาย USB แล้วรัน `adb tcpip 5555` ใหม่
- **มีหลายเครื่องเชื่อมต่อพร้อมกัน:** ระบุ `-s <device-ip>:5555` หรือ `-s <serial>` หน้าคำสั่ง `adb` เสมอ
- **`Release signing config is missing`:** ตรวจสอบว่า export ตัวแปร `FORM_RELEASE_STORE_FILE`, `FORM_RELEASE_STORE_PASSWORD`, `FORM_RELEASE_KEY_ALIAS` และ `FORM_RELEASE_KEY_PASSWORD` ครบทั้ง 4 ค่าแล้ว
