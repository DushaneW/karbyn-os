#!/bin/bash
# Sign a finished phone build with our own keys and pack it for installing and updating.
# Usage: scripts/release.sh SOURCE_DIR PIXEL_CODENAME
#
# Run it where the keys are safe: whoever has them can make updates that every phone accepts, and
# the owner of a rented server can read them. Lost keys mean that all phones have to be erased.
# Makes the keys the first time and asks for a passphrase.

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

[[ $# -eq 2 ]] || die "usage: $0 SOURCE_DIR PIXEL_CODENAME"
cd "$1"
readonly device=$2

build=
[[ ! -d releases ]] ||
    build=$(find releases -maxdepth 2 -name "$device-target_files.zip" -printf '%h\n' | sort | tail -n1)
[[ -n $build ]] || die "no finished build for $device, run scripts/build.sh first"
readonly number=${build##*/}

if [[ ! -d keys/$device ]]; then
    echo "making the keys for $device"
    sed 's/^\( *\)CN=GrapheneOS$/\1CN="Karbyn OS"/' script/generate-keys >script/generate-keys-karbyn
    grep -q 'CN="Karbyn OS"' script/generate-keys-karbyn || die "script/generate-keys has changed"
    bash script/generate-keys-karbyn "$device"
fi

script/generate-release.sh "$device" "$number"
cd "$build/release-$device-$number"
sha256sum -- *.zip >SHA256SUMS.txt
echo "done: $PWD"
echo "Keep a copy of $1/keys/$device in a safe place, encrypted and offline."
