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

# 1. Confirm Git repository exists
if ! command -v git >/dev/null 2>&1; then
    fail "git is not installed or not available in PATH."
fi

if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    fail "Current directory ($REPO_ROOT) is not a Git repository."
fi

# 2. Confirm protection metadata files exist
[ -f "AGENTS.md" ] || fail "Missing AGENTS.md"
[ -f "$MANIFEST_FILE" ] || fail "Missing $MANIFEST_FILE"
[ -f "$BASELINE_COMMIT_FILE" ] || fail "Missing $BASELINE_COMMIT_FILE"
[ -f "$SHA256_FILE" ] || fail "Missing $SHA256_FILE"
[ -f ".github/workflows/ui-protection.yml" ] || fail "Missing .github/workflows/ui-protection.yml"

# 3. Validate baseline commit hash format
BASELINE_COMMIT="$(tr -d '[:space:]' < "$BASELINE_COMMIT_FILE")"
if ! [[ "$BASELINE_COMMIT" =~ ^[0-9a-f]{40}$ ]]; then
    fail "Invalid baseline commit in $BASELINE_COMMIT_FILE: '$BASELINE_COMMIT'."
fi

if ! git cat-file -e "${BASELINE_COMMIT}^{commit}" 2>/dev/null; then
    fail "Baseline commit $BASELINE_COMMIT does not exist in local Git object database."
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

# 5. Confirm every listed path exists on disk
for path in "${PROTECTED_PATHS[@]}"; do
    [ -e "$path" ] || fail "Protected path missing from working tree: $path"
done

# 6. Verify current file SHA-256 checksums against protection/ui-baseline.sha256
if command -v sha256sum >/dev/null 2>&1; then
    sha256sum -c "$SHA256_FILE" --quiet || fail "SHA-256 checksum mismatch against $SHA256_FILE."
elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 -c "$SHA256_FILE" --quiet || fail "SHA-256 checksum mismatch against $SHA256_FILE."
else
    fail "Neither sha256sum nor shasum is installed."
fi

# 7. Confirm every protected file has a checksum entry in ui-baseline.sha256
for path in "${PROTECTED_PATHS[@]}"; do
    [ "$path" = "$SHA256_FILE" ] && continue
    [ "$path" = "$BASELINE_COMMIT_FILE" ] && continue
    if [ -f "$path" ]; then
        grep -q -- "$path" "$SHA256_FILE" || fail "Missing SHA-256 entry in $SHA256_FILE for: $path"
    fi
done

echo "UI Protection validation PASSED against baseline $BASELINE_COMMIT."
