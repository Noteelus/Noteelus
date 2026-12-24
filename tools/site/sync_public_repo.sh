#!/bin/bash
# Syncs the curated public site/ folder from this private repo into a clean checkout of
# https://github.com/noteelus/noteelus.github.io (preserving .git history and excluding nothing needed).
#
# Usage:
#   tools/site/sync_public_repo.sh --dry-run    preview changes without pushing
#   tools/site/sync_public_repo.sh --with-web   rebuild site/anywhere/ first, then sync and push
#   tools/site/sync_public_repo.sh              sync, commit, and push to noteelus/noteelus.github.io
set -euo pipefail
cd "$(dirname "$0")/../.."

PUBLIC_REPO="${PUBLIC_REPO:-https://github.com/Noteelus/noteelus.github.io.git}"
SITE_SRC="site"
DRY_RUN=false
WITH_WEB=false
for arg in "$@"; do
    case "$arg" in
        --dry-run) DRY_RUN=true ;;
        --with-web|--with-anywhere) WITH_WEB=true ;;
    esac
done

[ -d "$SITE_SRC" ] || { echo "Missing $SITE_SRC directory"; exit 1; }

if $WITH_WEB; then
    ./tools/site/build_web.sh
fi

# Rebuild guide, release notes HTML, and update manifest cleanly before syncing
python3 "$SITE_SRC/scripts/build_guide.py"
python3 "$SITE_SRC/scripts/build_release_notes.py"
python3 "$SITE_SRC/scripts/build_update_manifest.py"
if [ -f "tools/installer/sync_snapcraft_yaml.py" ] && [ -f "snap/snapcraft.yaml" ]; then
    python3 tools/installer/sync_snapcraft_yaml.py
fi

# Non-blocking reminder when site visuals may be lagging behind UI commits
python3 - <<'PY' || true
import subprocess, time
now = time.time()
for label, paths in (
    ("showcase", [":(glob)site/assets/*.jpg", "site/assets/clips/spaces.mp4", "site/assets/clips/split-live.mp4"]),
    ("guide", [":(glob)site/assets/guide/*.jpg"]),
):
    out = subprocess.check_output(["git", "log", "-1", "--format=%H %ct %cs", "--"] + paths, text=True).strip()
    if not out:
        continue
    sha, ts, date = out.split()
    age_days = int((now - int(ts)) // 86400)
    ui_commits = int(subprocess.check_output(
        ["git", "rev-list", "--count", f"{sha}..HEAD", "--", "feature", "core/designsystem", "composeApp/src/commonMain"],
        text=True,
    ).strip())
    if (age_days >= 14 and ui_commits > 0) or ui_commits >= 15:
        print(f"Note: {label} visuals last updated {date} ({age_days}d ago, {ui_commits} UI commits since).")
PY

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

echo "Cloning $PUBLIC_REPO ..."
if ! git clone --depth 1 "$PUBLIC_REPO" "$WORK/public" 2>/dev/null; then
    echo "Could not clone $PUBLIC_REPO."
    echo "Ensure the public repository exists on GitHub first (see docs/PUBLISHING_NOTEELUS_GITHUB_IO.md)."
    exit 1
fi

# Mirror site/ into the cloned public repo while preserving .git.
# If site/anywhere/ was not built locally (it is gitignored), preserve any existing /anywhere/ deployment.
RSYNC_EXTRA=()
if [ ! -f "$SITE_SRC/anywhere/index.html" ]; then
    RSYNC_EXTRA+=(--exclude 'anywhere')
fi
rsync -av --delete --exclude '.git' --exclude '.DS_Store' ${RSYNC_EXTRA[@]+"${RSYNC_EXTRA[@]}"} "$SITE_SRC"/ "$WORK/public"/

cd "$WORK/public"
git status --short

if [ -z "$(git status --porcelain)" ]; then
    echo "Public site is already up to date."
    exit 0
fi

if $DRY_RUN; then
    echo ""
    echo "[dry-run] Diff stat:"
    git diff --stat
    echo "[dry-run] Nothing was pushed."
    exit 0
fi

git add -A
git commit -m "chore(site): sync Noteelus website and showcase assets"
git push origin main
echo "Successfully pushed to $PUBLIC_REPO"
