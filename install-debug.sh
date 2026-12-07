#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APK_PATH="$SCRIPT_DIR/app/build/outputs/apk/debug/app-debug.apk"
PKG="app.form.kiosk"
ACTIVITY="app.form.kiosk/app.form.MainActivity"

export PATH="/opt/homebrew/share/android-commandlinetools/platform-tools:$PATH"

SERIAL=""
BUILD_FIRST=0
for arg in "$@"; do
  case "$arg" in
    --build|-b)
      BUILD_FIRST=1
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

if [[ "$BUILD_FIRST" -eq 1 ]]; then
  echo "🔨 กำลัง build app-debug.apk..."
  export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
  export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
  (cd "$SCRIPT_DIR" && ./gradlew :app:assembleDebug --console=plain)
fi

if [[ ! -f "$APK_PATH" ]]; then
  echo "❌ ไม่พบไฟล์ $APK_PATH"
  echo "   ลองรันใหม่ด้วย: $0 --build"
  exit 1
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
    echo "   กรุณาต่อสาย USB หรือ adb connect <ip>:5555 แล้วลองใหม่"
    exit 1
  elif [[ "${#DEVICES[@]}" -gt 1 ]]; then
    echo "⚠️ พบหลายเครื่องเชื่อมต่ออยู่ กรุณาระบุ serial:"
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
  echo "⚠️ ติดตั้งทับไม่สำเร็จ (อาจเกิดจากเครื่องลงเวอร์ชันที่เซ็นคนละคีย์ไว้)"
  echo "   หากต้องการลบของเก่าแล้วลงใหม่ (ข้อมูลเดิมจะถูกลบ):"
  echo "   adb ${ADB_ARGS[*]} uninstall $PKG && adb ${ADB_ARGS[*]} install \"$APK_PATH\""
  exit 1
fi

echo "🚀 Launching $ACTIVITY..."
adb "${ADB_ARGS[@]}" shell am force-stop "$PKG" || true
adb "${ADB_ARGS[@]}" shell am start -n "$ACTIVITY"
echo "✅ ติดตั้งและเปิดแอป FORM (Debug) เรียบร้อยแล้ว"
