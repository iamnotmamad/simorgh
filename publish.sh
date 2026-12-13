#!/usr/bin/env bash
# Publish the cleaned Simorgh repo to GitHub (iamnotmamad/simorgh).
# Run this in your own terminal:  ./publish.sh
# It will ask for your sudo password (once) and GitHub login (browser) if needed.

set -euo pipefail

REPO="iamnotmamad/simorgh"
REMOTE_URL="https://github.com/${REPO}.git"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

echo "==> Working directory: $SCRIPT_DIR"

# --- Safety: only ever run inside this cleaned repo, never the parent project ---
TOPLEVEL="$(git rev-parse --show-toplevel)"
if [ "$TOPLEVEL" != "$SCRIPT_DIR" ]; then
  echo "ERROR: git top-level ($TOPLEVEL) is not this folder ($SCRIPT_DIR). Aborting." >&2
  exit 1
fi

# --- Safety: refuse to publish if any secret-like file is staged/tracked ---
if git ls-files --cached | grep -Eiq '\.keystore$|\.jks$|^.*/keystore\.properties$|google-services\.json|\.apk$|\.aab$|local\.properties$'; then
  echo "ERROR: secret or build artifact detected in tracked files. Aborting." >&2
  git ls-files --cached | grep -Ei '\.keystore$|\.jks$|^.*/keystore\.properties$|google-services\.json|\.apk$|\.aab$|local\.properties$' >&2
  exit 1
fi
echo "==> Secret scan: clean"

# --- Git identity (local to this repo only) ---
git config user.name  >/dev/null 2>&1 || git config user.name  "iamnotmamad"
git config user.email >/dev/null 2>&1 || git config user.email "iamnotmamad@users.noreply.github.com"

# --- Commit anything not yet committed (first run: the whole tree) ---
if [ -n "$(git status --porcelain)" ]; then
  echo "==> Committing pending changes..."
  git add -A
  git commit -m "Initial public release" || echo "    (nothing new to commit)"
else
  echo "==> Working tree already committed ($(git rev-parse --short HEAD))"
fi

# --- Install GitHub CLI if missing (Arch/Omarchy: pacman) ---
if ! command -v gh >/dev/null 2>&1; then
  echo "==> github-cli not found, installing with pacman (you may be asked for sudo password)..."
  if command -v pacman >/dev/null 2>&1; then
    sudo pacman -S --needed --noconfirm github-cli
  else
    echo "ERROR: install GitHub CLI manually, then re-run this script:" >&2
    echo "  https://cli.github.com/  (or: sudo apt install gh / brew install gh)" >&2
    exit 1
  fi
fi

# --- GitHub login (interactive) ---
if ! gh auth status >/dev/null 2>&1; then
  echo "==> Please log in to GitHub. Follow the prompts (browser/device flow)..."
  gh auth login
fi
gh auth setup-git >/dev/null 2>&1 || true
echo "==> Logged in as: $(gh api user --jq .login)"

# --- Create the repo on GitHub if it does not exist yet ---
if ! gh repo view "$REPO" >/dev/null 2>&1; then
  echo "==> Creating https://github.com/${REPO} ..."
  gh repo create "$REPO" --public --description "Simorgh — Persian-localized on-device AI app (fork of Google AI Edge Gallery)"
fi

# --- Remote + push ---
if git remote get-url origin >/dev/null 2>&1; then
  git remote set-url origin "$REMOTE_URL"
else
  git remote add origin "$REMOTE_URL"
fi

BRANCH="$(git branch --show-current)"
[ -n "$BRANCH" ] || BRANCH="main"
echo "==> Pushing branch '$BRANCH' to $REMOTE_URL ..."
git push -u origin "$BRANCH"

echo
echo "Done! Published: https://github.com/${REPO}"
echo "CI build status: https://github.com/${REPO}/actions"
