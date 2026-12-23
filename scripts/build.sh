#!/bin/bash
# Build Karbyn OS. The default target is the emulator, which needs no phone and no vendor files.
# Usage: scripts/build.sh SOURCE_DIR [emulator|PIXEL_CODENAME]

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

[[ $# -eq 1 || $# -eq 2 ]] || die "usage: $0 SOURCE_DIR [emulator|PIXEL_CODENAME]"
readonly target=${2:-emulator}
cd "$1"
[[ -f vendor/karbyn/karbyn.mk ]] || die "the Karbyn OS layer is missing, run scripts/apply.sh"

memory_gib=$(($(awk '/^MemTotal/ {print $2}' /proc/meminfo) / 1024 / 1024))
((memory_gib >= 30)) || die "GrapheneOS needs 32 GiB of memory to build, this machine has $memory_gib"

# envsetup.sh is not written for strict mode.
set +o errexit +o nounset +o pipefail
source build/envsetup.sh || die "envsetup.sh failed"

if [[ $target == emulator ]]; then
    lunch sdk_phone64_x86_64-cur-userdebug || die "lunch failed"
    m || die "build failed"
    m emu_img_zip || die "the images could not be packed"
    echo "done: $PWD/out/target/product/emu64x/sdk-repo-linux-system-images.zip"
else
    yarnpkg --cwd vendor/adevtool/ install || die "adevtool setup failed"
    vendor/adevtool/bin/run generate-all -d "$target" || die "vendor files for $target could not be generated"
    lunch "$target-cur-user" || die "lunch failed"
    if get_build_var report_config | grep -qx SOONG_ONLY=true; then
        m target-files-package otatools-package || die "build failed"
    else
        m vendorbootimage vendorkernelbootimage target-files-package otatools-package ||
            die "build failed"
    fi
    export BUILD_NUMBER=${BUILD_NUMBER:-$(date -u +%Y%m%d00)}
    script/finalize.sh || die "the build could not be packed"
    echo "done: $PWD/releases/$BUILD_NUMBER, sign it with scripts/release.sh"
fi
