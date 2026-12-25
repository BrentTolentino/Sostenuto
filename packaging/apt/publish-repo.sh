#!/usr/bin/env bash
#
# Builds the signed Sostenuto APT repository directory that CI deploys to GitHub Pages.
#
# Usage: packaging/apt/publish-repo.sh <deb-file> <empty-site-dir>
#
# Environment:
#   APT_GPG_PRIVATE_KEY  required  ASCII-armored GPG secret key used to sign Release
#   APT_GPG_KEY_ID       optional  fingerprint or key id when the imported keyring has more than one key
#   APT_GPG_PASSPHRASE   optional  passphrase for the signing key (loopback pinentry)
#   EXPECTED_VERSION     optional  release version (X.Y.Z); the deb control Version must start with it
#
# Writes:
#   pool/main/s/sostenuto/sostenuto_<version>_amd64.deb
#   dists/stable/InRelease, dists/stable/Release, dists/stable/Release.gpg
#   dists/stable/main/binary-amd64/Packages and Packages.gz
#   sostenuto-archive-keyring.gpg
#   repo-version.txt
set -euo pipefail

usage() {
  echo "usage: publish-repo.sh <deb-file> <empty-site-dir>" >&2
  exit 2
}

die() {
  echo "publish-repo: $*" >&2
  exit 1
}

[ "$#" -eq 2 ] || usage
DEB_INPUT=$1
SITE_DIR=$2

[ -f "$DEB_INPUT" ] || die "deb file not found: $DEB_INPUT"
DEB=$(cd "$(dirname "$DEB_INPUT")" && pwd)/$(basename "$DEB_INPUT")

mkdir -p "$SITE_DIR"
SITE_DIR=$(cd "$SITE_DIR" && pwd)
if [ -n "$(ls -A "$SITE_DIR")" ]; then
  die "site directory must be empty: $SITE_DIR"
fi

for tool in dpkg-deb gpg gzip md5sum sha1sum sha256sum sha512sum stat; do
  command -v "$tool" >/dev/null 2>&1 || die "required tool not found: $tool"
done

if [ -z "${APT_GPG_PRIVATE_KEY:-}" ]; then
  die "APT_GPG_PRIVATE_KEY is not set; configure the APT signing secret (see docs/APT_REPO.md)"
fi

SUITE=stable
COMPONENT=main
ARCH=amd64
PACKAGE=sostenuto

package=$(dpkg-deb --field "$DEB" Package)
[ "$package" = "$PACKAGE" ] || die "expected deb Package $PACKAGE, got: $package"
arch=$(dpkg-deb --field "$DEB" Architecture)
[ "$arch" = "$ARCH" ] || die "expected deb Architecture $ARCH, got: $arch"
deb_version=$(dpkg-deb --field "$DEB" Version)
[ -n "$deb_version" ] || die "deb has no Version field"
[[ "$deb_version" =~ ^[A-Za-z0-9.+~-]+$ ]] || die "unexpected characters in deb Version: $deb_version"

EXPECTED_VERSION=${EXPECTED_VERSION:-$deb_version}
[[ "$EXPECTED_VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] ||
  die "expected version must look like X.Y.Z, got: $EXPECTED_VERSION"
case "$deb_version" in
  "$EXPECTED_VERSION"*) ;;
  *) die "deb Version $deb_version does not match expected version $EXPECTED_VERSION" ;;
esac

POOL_REL="pool/$COMPONENT/s/$PACKAGE"
POOL_DIR="$SITE_DIR/$POOL_REL"
POOL_NAME="${PACKAGE}_${deb_version}_${ARCH}.deb"
POOL_FILE="$POOL_DIR/$POOL_NAME"
DISTS_DIR="$SITE_DIR/dists/$SUITE"
PKG_REL="$COMPONENT/binary-$ARCH"
PKG_DIR="$DISTS_DIR/$PKG_REL"
PACKAGES="$PKG_DIR/Packages"
RELEASE="$DISTS_DIR/Release"
INRELEASE="$DISTS_DIR/InRelease"
RELEASE_GPG="$DISTS_DIR/Release.gpg"
KEYRING="$SITE_DIR/sostenuto-archive-keyring.gpg"

mkdir -p "$POOL_DIR" "$PKG_DIR"
cp "$DEB" "$POOL_FILE"
chmod 0644 "$POOL_FILE"

hash_file() {
  local tool=$1 file=$2
  "$tool" -- "$file" | cut -d' ' -f1
}

# Packages: the deb's control stanza plus the pool location and checksums apt checks on download.
control=$(dpkg-deb --field "$DEB")
{
  printf '%s\n' "$control"
  printf 'Filename: %s/%s\n' "$POOL_REL" "$POOL_NAME"
  printf 'Size: %s\n' "$(stat -c %s "$POOL_FILE")"
  printf 'MD5sum: %s\n' "$(hash_file md5sum "$POOL_FILE")"
  printf 'SHA1: %s\n' "$(hash_file sha1sum "$POOL_FILE")"
  printf 'SHA256: %s\n' "$(hash_file sha256sum "$POOL_FILE")"
  printf 'SHA512: %s\n' "$(hash_file sha512sum "$POOL_FILE")"
} > "$PACKAGES"
gzip -9 -n -c "$PACKAGES" > "$PACKAGES.gz"
chmod 0644 "$PACKAGES" "$PACKAGES.gz"

write_release() {
  local entry tool label path
  printf 'Origin: Sostenuto\n'
  printf 'Label: Sostenuto\n'
  printf 'Suite: %s\n' "$SUITE"
  printf 'Codename: %s\n' "$SUITE"
  printf 'Architectures: %s\n' "$ARCH"
  printf 'Components: %s\n' "$COMPONENT"
  printf 'Description: Sostenuto desktop music player APT repository\n'
  printf 'Date: %s\n' "$(LC_ALL=C date -Ru)"
  for entry in md5sum:MD5Sum sha1sum:SHA1 sha256sum:SHA256 sha512sum:SHA512; do
    tool=${entry%%:*}
    label=${entry##*:}
    printf '%s:\n' "$label"
    for path in "$PKG_REL/Packages" "$PKG_REL/Packages.gz"; do
      printf ' %s %s %s\n' \
        "$(hash_file "$tool" "$DISTS_DIR/$path")" \
        "$(stat -c %s "$DISTS_DIR/$path")" \
        "$path"
    done
  done
}
write_release > "$RELEASE"
chmod 0644 "$RELEASE"

GNUPGHOME=$(mktemp -d "${TMPDIR:-/tmp}/sostenuto-apt-gnupg.XXXXXX")
chmod 0700 "$GNUPGHOME"
export GNUPGHOME
pass_file=""
cleanup() {
  if [ -n "$pass_file" ]; then
    rm -f "$pass_file"
  fi
  if command -v gpgconf >/dev/null 2>&1; then
    gpgconf --homedir "$GNUPGHOME" --kill all >/dev/null 2>&1 || true
  fi
  rm -rf "$GNUPGHOME" || true
}
trap cleanup EXIT

if ! printf '%s\n' "$APT_GPG_PRIVATE_KEY" | gpg --batch --quiet --import; then
  die "failed to import APT_GPG_PRIVATE_KEY (expected an ASCII-armored GPG secret key)"
fi

key_id=""
if [ -n "${APT_GPG_KEY_ID:-}" ]; then
  [[ "$APT_GPG_KEY_ID" =~ ^[0-9A-Fa-f]{8,40}$ ]] ||
    die "APT_GPG_KEY_ID must be a hex key id or fingerprint"
  key_id=$({ gpg --batch --with-colons --list-secret-keys "$APT_GPG_KEY_ID" 2>/dev/null || true; } | awk -F: '
    $1 == "sec" { want = 1; next }
    want && $1 == "fpr" { print $10; exit }
  ')
  [ -n "$key_id" ] || die "APT_GPG_KEY_ID not found in imported secret keys: $APT_GPG_KEY_ID"
else
  mapfile -t fingerprints < <(gpg --batch --with-colons --list-secret-keys 2>/dev/null | awk -F: '
    $1 == "sec" { want = 1; next }
    want && $1 == "fpr" { print $10; want = 0 }
  ')
  case "${#fingerprints[@]}" in
    0) die "no secret key found in APT_GPG_PRIVATE_KEY" ;;
    1) key_id=${fingerprints[0]} ;;
    *) die "APT_GPG_PRIVATE_KEY contains ${#fingerprints[@]} secret keys; set APT_GPG_KEY_ID to choose one" ;;
  esac
fi

sign_args=(--batch --yes --no-tty --pinentry-mode loopback --local-user "$key_id" --digest-algo SHA256)
if [ -n "${APT_GPG_PASSPHRASE:-}" ]; then
  pass_file="$GNUPGHOME/passphrase"
  (umask 077 && printf '%s' "$APT_GPG_PASSPHRASE" > "$pass_file")
  sign_args+=(--passphrase-file "$pass_file")
fi

gpg "${sign_args[@]}" --clearsign --output "$INRELEASE" "$RELEASE"
gpg "${sign_args[@]}" --armor --detach-sign --output "$RELEASE_GPG" "$RELEASE"
if [ -n "$pass_file" ]; then
  rm -f "$pass_file"
  pass_file=""
fi
gpg --batch --export --output "$KEYRING" "$key_id"
[ -s "$KEYRING" ] || die "failed to export the APT archive public keyring"
chmod 0644 "$KEYRING" "$INRELEASE" "$RELEASE_GPG"

gpg --batch --verify "$INRELEASE" >/dev/null 2>&1 || die "InRelease signature verification failed"
gpg --batch --verify "$RELEASE_GPG" "$RELEASE" >/dev/null 2>&1 ||
  die "Release.gpg signature verification failed"

printf '%s\n' "$EXPECTED_VERSION" > "$SITE_DIR/repo-version.txt"
chmod 0644 "$SITE_DIR/repo-version.txt"

echo "apt-repo: $SITE_DIR (version $EXPECTED_VERSION, key $key_id)"
