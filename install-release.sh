#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APK_PATH="$SCRIPT_DIR/app/build/outputs/apk/release/app-release.apk"
PKG="app.form.kiosk"
ACTIVITY="app.form.kiosk/app.form.MainActivity"

export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"

# Pick a valid JAVA_HOME (falls back to Homebrew OpenJDK 25 if unset or invalid)
if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/java" ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home"
fi

BUILD_APK=1
RUN_AOT=1
ALLOW_DEBUG_SIGNING=0
SERIAL=""

usage() {
  cat <<EOF
Usage: $(basename "$0") [options] [device-serial-or-ip[:5555]]

Build Release APK, install via ADB, force ART AOT compile (-m speed), and launch FORM Kiosk.

Options:
  --no-build             Skip Gradle build and install existing app-release.apk
  --skip-aot             Skip ART AOT compile (cmd package compile -m speed -f)
  --allow-debug-signing  Pass -PallowDebugReleaseSigning=true (local testing only)
  -h, --help             Show this help message

Examples:
  ./install-release.sh                        # Build + install + AOT on single connected device
  ./install-release.sh 192.168.1.144:5555     # Connect/install on Remote ADB kiosk
  ./install-release.sh --no-build 192.168.1.144:5555
EOF
}

for arg in "$@"; do
  case "$arg" in
    --no-build|--install-only)
      BUILD_APK=0
      ;;
    --skip-aot)
      RUN_AOT=0
      ;;
    --allow-debug-signing)
      ALLOW_DEBUG_SIGNING=1
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    -*)
      echo "❌ ไม่รู้จัก option: $arg"
      usage
      exit 1
      ;;
    *)
      SERIAL="$arg"
      ;;
  esac
done

if ! command -v adb >/dev/null 2>&1; then
  echo "❌ ไม่พบคำสั่ง adb กรุณาติดตั้ง Android platform-tools ก่อน"
  exit 1
fi

if [[ "$BUILD_APK" -eq 1 ]]; then
  echo "🔨 กำลัง build Release APK..."
  GRADLE_ARGS=(:app:assembleRelease --console=plain)
  if [[ "$ALLOW_DEBUG_SIGNING" -eq 1 ]]; then
    GRADLE_ARGS+=(-PallowDebugReleaseSigning=true)
  fi
  (cd "$SCRIPT_DIR" && ./gradlew "${GRADLE_ARGS[@]}")
fi

if [[ ! -f "$APK_PATH" ]]; then
  echo "❌ ไม่พบไฟล์ $APK_PATH"
  echo "   ลองรันใหม่โดยไม่ใส่ --no-build"
  exit 1
fi

# Auto-append :5555 and adb connect if user passed an IP address
if [[ -n "$SERIAL" && "$SERIAL" =~ ^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+(:[0-9]+)?$ ]]; then
  if [[ "$SERIAL" != *:* ]]; then
    SERIAL="${SERIAL}:5555"
  fi
  echo "🌐 กำลังเชื่อมต่อ Remote ADB ($SERIAL)..."
  adb connect "$SERIAL" >/dev/null || true
fi

ADB_ARGS=()
if [[ -n "$SERIAL" ]]; then
  ADB_ARGS=(-s "$SERIAL")
else
  DEVICES=()
  while IFS= read -r line; do
    DEVICES+=("$line")
  done < <(adb devices | awk 'NR>1 && $2=="device" {print $1}')

  if [[ "${#DEVICES[@]}" -eq 0 ]]; then
    echo "❌ ไม่พบเครื่อง Android ที่เชื่อมต่ออยู่ (adb devices ว่างเปล่า)"
    echo "   กรุณาต่อสาย USB หรือรัน: $0 <device-ip>:5555"
    exit 1
  elif [[ "${#DEVICES[@]}" -gt 1 ]]; then
    echo "⚠️ พบหลายเครื่องเชื่อมต่ออยู่ กรุณาระบุ serial หรือ IP:"
    printf '   - %s\n' "${DEVICES[@]}"
    echo "   ตัวอย่าง: $0 ${DEVICES[0]}"
    exit 1
  fi
  ADB_ARGS=(-s "${DEVICES[0]}")
fi

echo "📱 Target device: ${ADB_ARGS[1]}"
echo "📦 Installing: $APK_PATH ($(du -h "$APK_PATH" | awk '{print $1}'))"

if ! adb "${ADB_ARGS[@]}" install -r -d "$APK_PATH"; then
  echo ""
  echo "⚠️ ติดตั้งทับไม่สำเร็จ (อาจเกิดจากคีย์เซ็นต่างจากเวอร์ชันเดิมบนเครื่อง)"
  echo "   หากต้องการลบของเก่าแล้วลงใหม่ (คำเตือน: ข้อมูลในเครื่องจะถูกลบ ควร backup ก่อน):"
  echo "   adb ${ADB_ARGS[*]} uninstall $PKG && $0 --no-build ${ADB_ARGS[1]}"
  exit 1
fi

if [[ "$RUN_AOT" -eq 1 ]]; then
  echo "⚡ กำลังบังคับ AOT compile (-m speed) บนเครื่อง..."
  adb "${ADB_ARGS[@]}" shell cmd package compile -m speed -f "$PKG"
fi

echo "🚀 กำลังเปิด $ACTIVITY..."
adb "${ADB_ARGS[@]}" shell am force-stop "$PKG" || true
adb "${ADB_ARGS[@]}" shell am start -n "$ACTIVITY"
echo "✅ Build, ติดตั้ง, AOT Compile และเปิดแอป FORM (Release) เรียบร้อยแล้ว"
