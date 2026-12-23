#!/bin/bash
# Do everything on a new server: install the tools, download the sources, build Karbyn OS.
# Usage: scripts/server.sh [emulator|PIXEL_CODENAME]
#
# For Debian 12 or Ubuntu 24.04 on x86_64, as root or with sudo. Safe to run again after an error.

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

[[ $# -le 1 ]] || die "usage: $0 [emulator|PIXEL_CODENAME]"
readonly target=${1:-emulator}
readonly source_dir=${KARBYN_SOURCE:-$HOME/karbyn}
readonly need_disk_gib=300

[[ $(uname -m) == x86_64 ]] || die "the build needs an Intel or AMD processor"
command -v apt-get >/dev/null || die "this script is written for Debian and Ubuntu"
memory_gib=$(($(awk '/^MemTotal/ {print $2}' /proc/meminfo) / 1024 / 1024))
((memory_gib >= 30)) || die "32 GiB of memory are needed, this machine has $memory_gib"
mkdir -p "$source_dir"
if [[ ! -d $source_dir/.repo ]]; then
    free_gib=$(($(df --output=avail -k "$source_dir" | tail -n1) / 1024 / 1024))
    ((free_gib >= need_disk_gib)) || die "$need_disk_gib GiB of free disk space are needed, there are $free_gib"
fi

echo "== installing tools"
as_root=()
((EUID == 0)) || as_root=(sudo)
"${as_root[@]}" apt-get update
"${as_root[@]}" apt-get install -y ca-certificates curl git gnupg openssh-client python3 rsync unzip \
    yarnpkg zip
if ! command -v repo >/dev/null; then
    # The launcher checks the signature of the tool that it downloads.
    "${as_root[@]}" curl -fsSo /usr/local/bin/repo \
        https://storage.googleapis.com/git-repo-downloads/repo
    "${as_root[@]}" chmod 755 /usr/local/bin/repo
fi
[[ -n $(git config --global user.name || true) ]] || git config --global user.name build
[[ -n $(git config --global user.email || true) ]] ||
    git config --global user.email build@karbyn.invalid

echo "== downloading the sources, more than 130 GB"
"$root/scripts/sync.sh" "$source_dir" "$(nproc)"

echo "== building for $target"
"$root/scripts/build.sh" "$source_dir" "$target"
