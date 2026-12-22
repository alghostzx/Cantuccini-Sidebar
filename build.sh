#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
IMAGE_NAME="cantuccini-android-builder:sdk35"
GRADLE_VOL="cantuccini-gradle-cache"
ANDROID_VOL="cantuccini-android-cache"

usage() {
    cat <<'EOF'
Usage: ./build.sh [command]

Commands:
  release     Run unit tests, build signed safe + full release APKs, and verify permissions + 16KB alignment (default)
  debug       Build safe + full debug APKs
  test        Run unit tests for both flavors
  verify      Verify safe + full release APKs (no INTERNET, no Accessibility in safe, 16KB alignment, signature)
  rebuild     Rebuild the Docker build image
  gradle ...  Run arbitrary gradle arguments inside Docker
  shell       Open an interactive shell inside the Docker build container
EOF
}

get_version_name() {
    grep -E 'versionName\s*=' "$SCRIPT_DIR/app/build.gradle.kts" | head -n1 | sed -E 's/.*"([^"]+)".*/\1/'
}

ensure_image() {
    if ! docker image inspect "$IMAGE_NAME" >/dev/null 2>&1; then
        echo "[build.sh] Building Docker image $IMAGE_NAME..."
        docker build -t "$IMAGE_NAME" "$SCRIPT_DIR"
    fi
}

run_in_docker() {
    local -a docker_args=(
        run --rm
        -u "$(id -u):$(id -g)"
        -e HOME=/tmp
        -e GRADLE_OPTS="-Duser.home=/tmp"
        -e GRADLE_USER_HOME=/gradle-cache
        -e ANDROID_USER_HOME=/android-cache
        -v "$SCRIPT_DIR:/workspace"
        -v "$GRADLE_VOL:/gradle-cache"
        -v "$ANDROID_VOL:/android-cache"
        -w /workspace
    )

    if [[ -e "$SCRIPT_DIR/keystore" ]]; then
        local keystore_real
        keystore_real="$(readlink -f "$SCRIPT_DIR/keystore")"
        if [[ -d "$keystore_real" ]]; then
            docker_args+=(
                -v "$keystore_real:/keystore:ro"
                -e CANTUCCINI_KEYSTORE_DIR=/keystore
            )
        fi
    fi

    docker "${docker_args[@]}" "$IMAGE_NAME" "$@"
}

verify_single_apk() {
    local flavor="$1"
    local apk_path="$2"

    if [[ ! -f "$SCRIPT_DIR/$apk_path" ]]; then
        echo "[build.sh] Release APK not found at $apk_path" >&2
        exit 1
    fi

    echo "[build.sh] [$flavor] Verifying APK permissions (must NOT contain INTERNET)..."
    local perms
    perms="$(run_in_docker aapt2 dump permissions "$apk_path")"
    echo "$perms"
    if echo "$perms" | grep -q "android.permission.INTERNET"; then
        echo "[build.sh] ERROR: [$flavor] APK unexpectedly declares android.permission.INTERNET!" >&2
        exit 1
    fi

    if [[ "$flavor" == "safe" ]]; then
        echo "[build.sh] [safe] Verifying manifest has NO AccessibilityService..."
        if run_in_docker aapt2 dump xmltree --file AndroidManifest.xml "$apk_path" | grep -q "BIND_ACCESSIBILITY_SERVICE"; then
            echo "[build.sh] ERROR: [safe] APK unexpectedly declares BIND_ACCESSIBILITY_SERVICE!" >&2
            exit 1
        fi
        echo "[build.sh] OK: [safe] has no AccessibilityService."
    fi

    echo "[build.sh] [$flavor] Verifying 16KB zip alignment..."
    run_in_docker zipalign -c -P 16 -v 4 "$apk_path" >/dev/null
    echo "[build.sh] OK: [$flavor] passes 16KB alignment check."

    echo "[build.sh] [$flavor] Verifying APK signature..."
    run_in_docker apksigner verify --print-certs "$apk_path"
}

verify_apks() {
    local version
    version="$(get_version_name)"
    local out_dir="app/build/outputs/apk/release-named"
    mkdir -p "$SCRIPT_DIR/$out_dir"

    for flavor in safe full; do
        local src="app/build/outputs/apk/${flavor}/release/app-${flavor}-release.apk"
        verify_single_apk "$flavor" "$src"
        cp "$SCRIPT_DIR/$src" "$SCRIPT_DIR/$out_dir/Cantuccini-Sidebar-${flavor}-v${version}.apk"
    done

    echo "[build.sh] Release APKs ready:"
    ls -lh "$SCRIPT_DIR/$out_dir/"Cantuccini-Sidebar-*-v"${version}".apk
}

CMD="${1:-release}"
case "$CMD" in
    -h|--help|help)
        usage
        ;;
    rebuild)
        docker build --no-cache -t "$IMAGE_NAME" "$SCRIPT_DIR"
        ;;
    release)
        ensure_image
        run_in_docker gradle --no-daemon testSafeDebugUnitTest testFullDebugUnitTest assembleSafeRelease assembleFullRelease
        verify_apks
        ;;
    debug)
        ensure_image
        run_in_docker gradle --no-daemon assembleSafeDebug assembleFullDebug
        ;;
    test)
        ensure_image
        run_in_docker gradle --no-daemon testSafeDebugUnitTest testFullDebugUnitTest
        ;;
    verify)
        ensure_image
        verify_apks
        ;;
    gradle)
        shift
        ensure_image
        run_in_docker gradle --no-daemon "$@"
        ;;
    shell)
        ensure_image
        docker run --rm -it \
            -u "$(id -u):$(id -g)" \
            -e HOME=/tmp \
            -v "$SCRIPT_DIR:/workspace" \
            -v "$GRADLE_VOL:/gradle-cache" \
            -v "$ANDROID_VOL:/android-cache" \
            -w /workspace \
            "$IMAGE_NAME" bash
        ;;
    *)
        echo "Unknown command: $CMD" >&2
        usage
        exit 1
        ;;
esac
