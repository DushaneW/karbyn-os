#!/bin/bash
# Download the pinned GrapheneOS release and put the Karbyn OS layer on top of it.
# Usage: scripts/sync.sh SOURCE_DIR [JOBS]

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

[[ $# -eq 1 || $# -eq 2 ]] || die "usage: $0 SOURCE_DIR [JOBS]"
readonly source_dir=$1
readonly jobs=${2:-8}
command -v repo >/dev/null || die "repo is not installed"

mkdir -p "$source_dir"
cd "$source_dir"
repo init -u https://github.com/GrapheneOS/platform_manifest.git -b "refs/tags/$release"

# The release manifest pins every repository by commit hash, so this signature covers all sources.
git -C .repo/manifests -c gpg.ssh.allowedSignersFile="$root/upstream/allowed_signers" \
    verify-tag "$release" || die "release $release is not signed by GrapheneOS"
[[ $(git -C .repo/manifests rev-parse HEAD) == $(git -C .repo/manifests rev-parse "$release^{commit}") ]] ||
    die "the manifest checkout is not release $release"

mkdir -p .repo/local_manifests
cp "$root/vendor/karbyn/manifest/karbyn.xml" .repo/local_manifests/karbyn.xml
repo sync -c -d -j"$jobs"

"$root/scripts/apply.sh" .
