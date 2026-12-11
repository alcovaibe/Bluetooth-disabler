#!/usr/bin/env bash
# Prepare a QR-only branch. A maintainer opens and merges the PR after CI.
set -euo pipefail

QR_FILE='docs/bluetooth-disable-device-owner-qr.png'
ASSET_NAME='bluetooth-disable-device-owner-qr.png'
LATEST_RELEASE="$(gh api "repos/${GITHUB_REPOSITORY}/releases/latest")"
LATEST_TAG="$(jq -er '.tag_name' <<< "$LATEST_RELEASE")"
RELEASE_ID="$(jq -er '.id | select(type == "number")' <<< "$LATEST_RELEASE")"

if [[ -n "${RELEASE_TAG:-}" && "$RELEASE_TAG" != "$LATEST_TAG" ]]; then
  echo "${RELEASE_TAG} is not the latest stable release (${LATEST_TAG}); leaving shared QR unchanged."
  exit 0
fi

QR_DIR="$(mktemp -d "${RUNNER_TEMP}/release-qr.XXXXXX")"
trap 'rm -rf "$QR_DIR"' EXIT
gh release download "$LATEST_TAG" --repo "$GITHUB_REPOSITORY" \
  --pattern "$ASSET_NAME" --dir "$QR_DIR"
test -s "$QR_DIR/$ASSET_NAME"

# Do not prepare an outdated branch if Latest changed during the download.
CURRENT_RELEASE_ID="$(gh api "repos/${GITHUB_REPOSITORY}/releases/latest" --jq '.id')"
if [[ "$CURRENT_RELEASE_ID" != "$RELEASE_ID" ]]; then
  echo "Latest changed during QR download; run this workflow again for the current release."
  exit 0
fi

mkdir -p docs
cp "$QR_DIR/$ASSET_NAME" "$QR_FILE"
git add -- "$QR_FILE"
if git diff --cached --quiet; then
  echo 'Shared QR already matches the latest published release.'
  exit 0
fi

# The content suffix makes reruns reusable without force-pushing over a PR.
QR_HASH="$(sha256sum "$QR_FILE" | cut -d ' ' -f 1)"
BRANCH="automation/device-owner-qr-${RELEASE_ID}-${QR_HASH:0:12}"
REMOTE_REF="refs/heads/${BRANCH}"
EXISTING="$(git ls-remote --heads origin "$REMOTE_REF")"
if [[ -n "$EXISTING" ]]; then
  git fetch --no-tags origin "$REMOTE_REF"
  if ! git diff --cached --quiet FETCH_HEAD -- "$QR_FILE"; then
    echo "::error::Existing QR branch has different image content; inspect ${BRANCH} before retrying."
    exit 1
  fi
  echo "Reusing existing QR update branch: ${BRANCH}"
else
  git switch -c "$BRANCH"
  git config user.name 'github-actions[bot]'
  git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
  git commit -m "docs: update Device Owner QR for ${LATEST_TAG}"
  git push origin "HEAD:${REMOTE_REF}"
fi

COMPARE_URL="https://github.com/${GITHUB_REPOSITORY}/compare/main...${BRANCH}?expand=1"
echo "::notice::QR update branch is ready. Open a pull request: ${COMPARE_URL}"
{
  echo '## Device Owner QR update is ready'
  echo
  echo "[Create or view the QR pull request](${COMPARE_URL})"
  echo
  echo 'Create the pull request manually, wait for CI Gate, then merge it into main.'
  echo 'The QR in main stays unchanged until that pull request is merged.'
} >> "$GITHUB_STEP_SUMMARY"
