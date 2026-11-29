#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

MANIFEST_FILE="protection/protected-ui-files.txt"
BASELINE_COMMIT_FILE="protection/ui-baseline.commit"
SHA256_FILE="protection/ui-baseline.sha256"

fail() {
    echo "UI PROTECTION FAILURE: $1" >&2
    exit 1
}

# 1. Confirm Git repository exists and root matches
if ! command -v git >/dev/null 2>&1; then
    fail "git is not installed or not available in PATH."
fi

if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    fail "Current directory ($REPO_ROOT) is not a Git repository. Initialize/restore the verified Git repository and obtain user approval before creating a baseline."
fi

GIT_TOPLEVEL="$(git rev-parse --show-toplevel)"
if [ "$GIT_TOPLEVEL" != "$REPO_ROOT" ]; then
    fail "Git repository root ($GIT_TOPLEVEL) does not match project root ($REPO_ROOT)."
fi

# 2. Confirm protection metadata files exist
[ -f "AGENTS.md" ] || fail "Missing AGENTS.md"
[ -f "$MANIFEST_FILE" ] || fail "Missing $MANIFEST_FILE"
[ -f "$BASELINE_COMMIT_FILE" ] || fail "Missing $BASELINE_COMMIT_FILE"
[ -f "$SHA256_FILE" ] || fail "Missing $SHA256_FILE"
[ -f ".github/workflows/ui-protection.yml" ] || fail "Missing .github/workflows/ui-protection.yml"

# 3. Validate baseline commit hash format and Git ancestry
BASELINE_COMMIT="$(tr -d '[:space:]' < "$BASELINE_COMMIT_FILE")"
if ! [[ "$BASELINE_COMMIT" =~ ^[0-9a-f]{40}$ ]]; then
    fail "Invalid or unapproved baseline commit in $BASELINE_COMMIT_FILE: '$BASELINE_COMMIT'. Obtain user approval of the original UI and record the 40-char SHA-1 commit hash."
fi

if ! git cat-file -e "${BASELINE_COMMIT}^{commit}" 2>/dev/null; then
    fail "Baseline commit $BASELINE_COMMIT does not exist in local Git object database (ensure full git history is fetched)."
fi

if git rev-parse --verify HEAD >/dev/null 2>&1; then
    if ! git merge-base --is-ancestor "$BASELINE_COMMIT" HEAD 2>/dev/null; then
        fail "Baseline commit $BASELINE_COMMIT is not an ancestor of current HEAD ($(git rev-parse HEAD))."
    fi
fi

# 4. Load protected paths from manifest
PROTECTED_PATHS=()
while IFS= read -r raw_line || [ -n "$raw_line" ]; do
    line="${raw_line%%#*}"
    line="$(echo "$line" | sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//')"
    [ -z "$line" ] && continue
    PROTECTED_PATHS+=("$line")
done < "$MANIFEST_FILE"

[ "${#PROTECTED_PATHS[@]}" -gt 0 ] || fail "$MANIFEST_FILE contains no protected paths."

# Ensure manifest and baseline files themselves remain listed
for required_meta in "AGENTS.md" "$MANIFEST_FILE" "$BASELINE_COMMIT_FILE" "$SHA256_FILE" "scripts/validate-ui.sh" ".github/workflows/ui-protection.yml"; do
    found=0
    for p in "${PROTECTED_PATHS[@]}"; do
        if [ "$p" = "$required_meta" ]; then
            found=1
            break
        fi
    done
    [ "$found" -eq 1 ] || fail "Required protection file '$required_meta' is missing from $MANIFEST_FILE."
done

# 5. Confirm every listed path exists on disk
for path in "${PROTECTED_PATHS[@]}"; do
    [ -e "$path" ] || fail "Protected path missing from working tree: $path"
done

# 6. Compare protected files against the approved Git baseline commit
DIFF_OUTPUT="$(git diff --name-status --find-renames "$BASELINE_COMMIT" -- "${PROTECTED_PATHS[@]}")"
if [ -n "$DIFF_OUTPUT" ]; then
    echo "$DIFF_OUTPUT" >&2
    fail "Working tree differs from approved baseline commit $BASELINE_COMMIT in protected UI/protection paths."
fi

STAGED_OUTPUT="$(git diff --cached --name-status --find-renames -- "${PROTECTED_PATHS[@]}")"
if [ -n "$STAGED_OUTPUT" ]; then
    echo "$STAGED_OUTPUT" >&2
    fail "Staged changes detected in protected UI/protection paths."
fi

# 7. Detect untracked additions under protected UI directories
UI_WATCH_DIRS=(
    "app/src/main/java/com/example/framescope/ui"
    "app/src/main/res/drawable"
    "app/src/main/res/font"
    "app/src/main/res/layout"
    "app/src/main/res/mipmap-anydpi-v26"
    "app/src/main/res/mipmap-hdpi"
    "app/src/main/res/mipmap-mdpi"
    "app/src/main/res/mipmap-xhdpi"
    "app/src/main/res/mipmap-xxhdpi"
    "app/src/main/res/mipmap-xxxhdpi"
    "app/src/main/res/values"
    "app/src/main/res/values-night"
    "protection"
)
UNTRACKED_OUTPUT="$(git ls-files --others --exclude-standard -- "${UI_WATCH_DIRS[@]}")"
if [ -n "$UNTRACKED_OUTPUT" ]; then
    echo "$UNTRACKED_OUTPUT" >&2
    fail "Untracked file(s) detected inside protected UI/resource directories."
fi

# 8. Verify SHA-256 manifest itself matches the baseline commit (anti-tampering)
if ! git diff --quiet "$BASELINE_COMMIT" -- "$SHA256_FILE"; then
    fail "$SHA256_FILE has been modified relative to baseline commit $BASELINE_COMMIT."
fi

# 9. Verify current file SHA-256 checksums against protection/ui-baseline.sha256
if command -v sha256sum >/dev/null 2>&1; then
    sha256sum -c "$SHA256_FILE" --quiet || fail "SHA-256 checksum mismatch against $SHA256_FILE."
elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 -c "$SHA256_FILE" --quiet || fail "SHA-256 checksum mismatch against $SHA256_FILE."
else
    fail "Neither sha256sum nor shasum is installed."
fi

# 10. Confirm every protected file (except ui-baseline.sha256 and ui-baseline.commit) has a checksum entry
for path in "${PROTECTED_PATHS[@]}"; do
    [ "$path" = "$SHA256_FILE" ] && continue
    [ "$path" = "$BASELINE_COMMIT_FILE" ] && continue
    if [ -f "$path" ]; then
        awk -v target="$path" '$2 == target && $1 ~ /^[0-9a-f]{64}$/ { found=1 } END { exit !found }' "$SHA256_FILE" || fail "Missing SHA-256 entry in $SHA256_FILE for: $path"
    fi
done

echo "UI Protection validation PASSED against baseline $BASELINE_COMMIT."
