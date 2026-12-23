#!/bin/bash
# Copy vendor/karbyn into a synced source tree and apply the patches. Safe to run again after edits.
# Usage: scripts/apply.sh SOURCE_DIR

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

[[ $# -eq 1 ]] || die "usage: $0 SOURCE_DIR"
cd "$1"
export GIT_COMMITTER_NAME="Karbyn OS" GIT_COMMITTER_EMAIL=build@karbyn.invalid
[[ -d .repo ]] || die "$1 is not a repo checkout, run scripts/sync.sh first"

mapfile -t projects < <(cd "$root/patches" && find . -name '*.patch' -printf '%P\n' | xargs -r -n1 dirname | sort -u)
((${#projects[@]} > 0)) || die "no patches found in $root/patches"

mkdir -p vendor/karbyn
rsync -a --delete "$root/vendor/karbyn/" vendor/karbyn/

for project in "${projects[@]}"; do
    [[ -d $project ]] || die "patches/$project has no matching project in the source tree"
    # Back to the pinned revision, which drops the patches from an earlier run.
    repo sync -l -d "$project"
    git -C "$project" am --committer-date-is-author-date "$root/patches/$project"/*.patch ||
        { git -C "$project" am --abort; die "patches for $project do not apply to $release"; }
done

echo "Karbyn OS layer applied to GrapheneOS $release, patched: ${projects[*]}"
