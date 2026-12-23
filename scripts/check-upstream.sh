#!/bin/bash
# Exit with 1 when GrapheneOS has a newer stable release than the one Karbyn OS is based on.
# Usage: scripts/check-upstream.sh [PIXEL_CODENAME]

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

readonly device=${1:-tegu}
read -r latest _ < <(curl -fsS --retry 3 "https://releases.grapheneos.org/$device-stable") ||
    die "could not read the latest release for $device"
[[ $latest =~ ^[0-9]{10}$ ]] || die "unexpected release number: $latest"

if ((latest > release)); then
    echo "GrapheneOS $latest is out, Karbyn OS is on $release"
    exit 1
fi
echo "up to date with GrapheneOS $release"
