# FORM — Body Composition Kiosk (Android)

Native Android Kiosk application (`app.form.kiosk`) built with **Kotlin**, **Jetpack Compose**, **Room + SQLCipher**, and a custom **JNI/C Serial HAL**. Designed to run vendor-neutrally on Android 11+ (API 30+) kiosks including **ZC-356** and **Raspberry Pi 5** (AOSP / LineageOS / Emteria.OS).

---

## System Architecture (3-Module Structure)

The repository is organized into **3 Gradle modules** with strict, acyclic dependencies (`:app` -> `:core-hal` -> `:core-model`):

```mermaid
flowchart TB
    subgraph APP[":app — Android Application (UI, Orchestration, Storage & Kiosk Runtime)"]
        direction TB
        UI["Compose UI\nui.kiosk · ui.admin · ui.kit · harness"]
        SESSION["Session & Flow\nScanSessionController · KioskFlowController"]
        ADMIN["Admin & Settings\nAdminController · AppSettingsStore · BackupTransfer"]
        POWER["Kiosk & Power\nLockTaskController · BoardWatchdogController\nKioskSystemController · IdlePowerController · KioskWatchdog"]
        REPORT["Report & Audio\nReportPipeline · A4/58mm Renderers · Audio"]
        DATA["Encrypted Storage\nRoom + SQLCipher · ReportFileManager"]

        UI --> SESSION
        UI --> ADMIN
        UI --> POWER
        SESSION --> REPORT
        SESSION --> DATA
        ADMIN --> DATA
        ADMIN --> REPORT
    end

    subgraph HAL[":core-hal — Hardware Abstraction Layer (Android Library + JNI/C)"]
        direction TB
        SCALE["Scale Driver\nA70ScaleDevice · A70FrameParser"]
        BIA["8-Point BIA Driver\nBmh05108Device · Bmh05108Protocol · D0Decoder"]
        PRINTER["Printer Drivers\nEscPos58mmPrinter · UsbIppA4Printer · LanA4Printer"]
        SERIAL["Serial Core & Discovery\nManagedSerialPort · SerialPortDiscovery · form_serial.c (JNI)"]

        SCALE --> SERIAL
        BIA --> SERIAL
        PRINTER --> SERIAL
    end

    subgraph MODEL[":core-model — Pure Kotlin JVM Domain (Zero Android Dependencies)"]
        direction TB
        DOMAIN["CanonicalScan · ScanEvaluator · PlausibilityGuard\nGuidanceEngine · ScanRepository · UnitFormatter\nPhoneNormalizer · KioskErrorCode"]
    end

    subgraph HW["Physical Hardware & Android OS"]
        direction LR
        HW_SCALE["Weight Scale\nUART / USB-Serial"]
        HW_BIA["8-Point BIA Module\nUART / USB-Serial"]
        HW_PRINT["Printers\n58mm ESC/POS · USB IPP A4 · LAN A4"]
        HW_OS["Android OS\nDevicePolicyManager (LockTask/Reboot)\nKernel /dev/watchdog"]
    end

    SESSION --> SCALE
    SESSION --> BIA
    ADMIN --> SERIAL
    REPORT --> PRINTER
    POWER --> HW_OS

    APP --> MODEL
    HAL --> MODEL

    SERIAL --> HW_SCALE
    SERIAL --> HW_BIA
    PRINTER --> HW_PRINT
```

---

## Module Responsibilities

| Module | Type | Responsibility |
| :--- | :--- | :--- |
| **`:core-model`** | Pure Kotlin (JVM) | Domain models (`CanonicalScan`), body composition evaluation (`ScanEvaluator`, `PlausibilityGuard`), health guidance (`GuidanceEngine`), repository interface (`ScanRepository`), formatting & validation. Zero Android framework dependencies. |
| **`:core-hal`** | Android Library + C/NDK | Hardware drivers for A70 weight scale, BMH05108 8-point BIA, and 58mm ESC/POS / USB IPP A4 / LAN A4 printers. Includes `ManagedSerialPort`, `SerialPortDiscovery` (auto-detects `/dev/ttyUSB*`, `ttyAMA*`, `ttyACM*`, `ttyS*`), and blocking JNI serial I/O (`form_serial.c`). |
| **`:app`** | Android Application | Jetpack Compose Kiosk & Admin UI, session state machine, encrypted Room + SQLCipher storage, A4 PDF & 58mm thermal report rendering, and vendor-neutral Kiosk management (Device Owner `LockTask`, standard Android Freeze Watchdog, and ZC-356 fallback). |

---

## Build, Test & Provisioning

```bash
# Run unit tests across modules
./gradlew :core-model:test :core-hal:testDebugUnitTest :app:testDebugUnitTest --console=plain

# Run Android Lint
./gradlew :core-hal:lintDebug :app:lintDebug --console=plain

# Build and install debug APK over ADB
./install-debug.sh --build
```

### Standard Android Kiosk Provisioning (Device Owner)

Run once on a clean device (AOSP / LineageOS / Emteria.OS / ZC-356) to enable permanent HOME Launcher, silent LockTask Mode, and Device Owner Watchdog reboot without root:

```bash
adb shell dpm set-device-owner app.form.kiosk/app.form.power.FormDeviceAdminReceiver
```
