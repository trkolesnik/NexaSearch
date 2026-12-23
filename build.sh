#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

echo "=========================================="
echo "   NexaSearch — Сборка APK"
echo "=========================================="

# 1. Проверка Java
if ! command -v java >/dev/null 2>&1; then
  echo "[ОШИБКА] Java не найдена. Установите: pkg install openjdk-17"
  exit 1
fi
echo "[OK] Java: $(java -version 2>&1 | head -n 1)"

# 2. Проверка Gradle
GRADLE_CMD="./gradlew"
if [ ! -f "./gradlew" ]; then
  if command -v gradle >/dev/null 2>&1; then
    GRADLE_CMD="gradle"
  else
    echo "[ОШИБКА] Gradle не найден. Установите: pkg install gradle"
    exit 1
  fi
else
  chmod +x ./gradlew
fi
echo "[OK] Используется сборщик: $GRADLE_CMD"

# 3. Проверка Android SDK
SDK_DIR="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/android-sdk}}"
if [ ! -d "$SDK_DIR" ]; then
  echo "[ОШИБКА] Android SDK не найден по пути: $SDK_DIR"
  exit 1
fi
export ANDROID_HOME="$SDK_DIR"
export ANDROID_SDK_ROOT="$SDK_DIR"
echo "[OK] Android SDK: $SDK_DIR"

# 4. Проверка Build Tools
BUILD_TOOLS_DIR="$(ls -1d "$SDK_DIR/build-tools/"* 2>/dev/null | sort -V | tail -n 1 || true)"
if [ -z "$BUILD_TOOLS_DIR" ]; then
  echo "[ОШИБКА] Build Tools не найдены в $SDK_DIR/build-tools"
  exit 1
fi
echo "[OK] Build Tools: $BUILD_TOOLS_DIR"

# 5. Проверка AAPT2 (для Termux arm64-v8a)
TERMUX_AAPT2="/data/data/com.termux/files/usr/bin/aapt2"
AAPT2_FLAG=""
if [ -x "$TERMUX_AAPT2" ]; then
  AAPT2_FLAG="-Pandroid.aapt2FromMavenOverride=$TERMUX_AAPT2"
  echo "[OK] AAPT2 Termux: $TERMUX_AAPT2"
elif command -v aapt2 >/dev/null 2>&1; then
  SYS_AAPT2="$(command -v aapt2)"
  AAPT2_FLAG="-Pandroid.aapt2FromMavenOverride=$SYS_AAPT2"
  echo "[OK] AAPT2: $SYS_AAPT2"
else
  echo "[ПРЕДУПРЕЖДЕНИЕ] Системный aapt2 не найден, используется встроенный Gradle AAPT2."
fi

# 6. Проверка инструментов подписи
APKSIGNER_BIN="$(command -v apksigner || echo "$BUILD_TOOLS_DIR/apksigner")"
if [ ! -x "$APKSIGNER_BIN" ]; then
  echo "[ОШИБКА] apksigner не найден. Проверьте пакет apksigner или Build Tools."
  exit 1
fi
echo "[OK] apksigner: $APKSIGNER_BIN"

# 7. Проверка свободного места
FREE_KB=$(df -k . | awk 'NR==2 {print $4}')
FREE_MB=$((FREE_KB / 1024))
echo "[OK] Свободно памяти на диске: ${FREE_MB} МБ"
if [ "$FREE_MB" -lt 600 ]; then
  echo "[ПРЕДУПРЕЖДЕНИЕ] Мало свободного места (${FREE_MB} МБ). Сборка может завершиться ошибкой."
fi

# Создаём local.properties только в Termux, если отсутствует
if [ -d "/data/data/com.termux" ] && [ ! -f "local.properties" ] && [ -d "$SDK_DIR" ]; then
  echo "sdk.dir=$SDK_DIR" > local.properties
  echo "[OK] Создан local.properties -> $SDK_DIR"
fi

# 8. Проверка или генерация debug.keystore ДО запуска Gradle (требуется в app/build.gradle.kts)
KEYSTORE_FILE="debug.keystore"
if [ ! -f "$KEYSTORE_FILE" ]; then
  echo ">>> Генерация debug.keystore..."
  keytool -genkeypair -v \
    -keystore "$KEYSTORE_FILE" \
    -storepass android \
    -alias androiddebugkey \
    -keypass android \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Android Debug,O=NexaSearch,C=RU"
fi
echo "[OK] Keystore: $KEYSTORE_FILE"

# 9. Сборка проекта
echo ""
echo ">>> Запуск Gradle assembleDebug..."
$GRADLE_CMD :app:assembleDebug --no-daemon --no-configuration-cache --max-workers=2 $AAPT2_FLAG

DEBUG_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -f "$DEBUG_APK" ]; then
  echo "[ОШИБКА] APK не найден: $DEBUG_APK"
  exit 1
fi

OUTPUT_APK="NexaSearch.apk"
cp "$DEBUG_APK" "$OUTPUT_APK"

# 10. Проверка целостности и подписи APK
echo ">>> Проверка целостности и подписи APK..."
if command -v unzip >/dev/null 2>&1; then
  unzip -t "$OUTPUT_APK" >/dev/null
  echo "[OK] Целостность ZIP/APK проверена"
fi
if ! "$APKSIGNER_BIN" verify --verbose "$OUTPUT_APK" >/dev/null 2>&1; then
  echo ">>> Повторная подпись APK ключом $KEYSTORE_FILE..."
  "$APKSIGNER_BIN" sign \
    --ks "$KEYSTORE_FILE" \
    --ks-pass pass:android \
    --ks-key-alias androiddebugkey \
    --key-pass pass:android \
    "$OUTPUT_APK"
fi
"$APKSIGNER_BIN" verify --verbose "$OUTPUT_APK"

# 11. Копирование в ./dist и Download
mkdir -p ./dist
cp "$OUTPUT_APK" "./dist/$OUTPUT_APK"

DOWNLOAD_TARGET="/storage/emulated/0/Download/$OUTPUT_APK"
if [ -d "/storage/emulated/0/Download" ] && [ -w "/storage/emulated/0/Download" ]; then
  cp "$OUTPUT_APK" "$DOWNLOAD_TARGET"
  echo "[OK] Скопировано в $DOWNLOAD_TARGET"
elif [ -d "$HOME/storage/downloads" ] && [ -w "$HOME/storage/downloads" ]; then
  cp "$OUTPUT_APK" "$HOME/storage/downloads/$OUTPUT_APK"
  echo "[OK] Скопировано в $HOME/storage/downloads/$OUTPUT_APK"
else
  echo "[ИНФО] Папка Download недоступна (выполните termux-setup-storage). APK сохранён в ./$OUTPUT_APK и ./dist/$OUTPUT_APK"
fi

echo ""
echo "=========================================="
echo "  ГОТОВО! Подписанный APK: ./$OUTPUT_APK"
echo "=========================================="
