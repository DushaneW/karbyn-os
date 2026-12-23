# Shared by the other scripts, which must run on Linux.
set -o errexit -o nounset -o pipefail

root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
readonly root
release=$(<"$root/upstream/release")
readonly release

die() {
    echo "error: $*" >&2
    exit 1
}
