# Sostenuto APT repository (Linux Mint)

Sostenuto's `.deb` is published into a signed APT repository on GitHub Pages. Linux Mint users add
the repository once; `apt` and Mint Update Manager then offer new Sostenuto versions with normal
updates. CachyOS uses the `packaging/aur/PKGBUILD` (the AUR package `sostenuto` once submission
reopens) or the AppImage, so no APT setup is needed there.

- **Workflow:** `.github/workflows/desktop-apt-repo.yml`
- **Builder/signer:** `packaging/apt/publish-repo.sh`
- **Repository suite/component:** `stable` / `main`, architecture `amd64`
- **Expected site:** `https://brenttolentino.github.io/Sostenuto/` (the workflow job summary prints
  the exact `base_url` GitHub reports)
- **Signing secrets:** `APT_GPG_PRIVATE_KEY` (required), `APT_GPG_KEY_ID` (optional when the key
  file contains one secret key), `APT_GPG_PASSPHRASE` (optional when the key has no passphrase).

The repository keeps only the latest release's `.deb`, so the published site stays well under
GitHub Pages' 1 GB limit. Older installers stay on the GitHub Releases page. Pre-release releases
are skipped, and the workflow refuses to replace a published version with an older one.

## 1. One-time owner setup

### 1.1 Create the APT signing key

Run on your machine (not in the repository):

```bash
gpg --quick-generate-key "Sostenuto APT Repository Signing Key" rsa4096 sign 2y
```

Use a passphrase when gpg asks (recommended); an empty passphrase also works.

Find the full fingerprint:

```bash
gpg --list-secret-keys --with-fingerprint --keyid-format LONG \
  "Sostenuto APT Repository Signing Key"
```

Copy the 40-hex-character fingerprint shown on the `Fingerprint:` or
`Key fingerprint =` line under `sec`, removing any spaces. Use that value as `<FINGERPRINT>`
below. Export the secret key in ASCII armor:

```bash
gpg --armor --export-secret-keys <FINGERPRINT> > sostenuto-apt-signing-key.asc
```

Upload it as repository Actions secrets from the repository folder:

```bash
gh secret set APT_GPG_PRIVATE_KEY < sostenuto-apt-signing-key.asc
gh secret set APT_GPG_KEY_ID --body "<FINGERPRINT>"
gh secret set APT_GPG_PASSPHRASE      # paste the key passphrase at the prompt; skip if none
gh secret list
```

- `APT_GPG_PRIVATE_KEY` is required.
- `APT_GPG_KEY_ID` is optional when the exported file contains one secret key; setting it is
  recommended.
- `APT_GPG_PASSPHRASE` is optional when the key has no passphrase; set it if the key is protected.
- Delete the exported file afterwards (`shred -u sostenuto-apt-signing-key.asc`) or keep an offline
  backup in a secure place. Never commit it or paste it into an issue, log or chat.
- The key expires after two years. Before it expires, extend it with
  `gpg --quick-set-expire <FINGERPRINT> 2y`, re-export the secret key, and update the
  `APT_GPG_PRIVATE_KEY` secret. If you replace it with a new key, also update `APT_GPG_KEY_ID` and
  `APT_GPG_PASSPHRASE`, and Mint users must re-download the public keyring (section 2).

### 1.2 Enable GitHub Pages

In the repository on GitHub: **Settings → Pages → Build and deployment → Source: GitHub Actions**.
No branch or Jekyll build is needed; the workflow uploads the repository files as a Pages artifact.
The expected site URL is `https://brenttolentino.github.io/Sostenuto/`; the workflow job summary
prints the exact URL GitHub reports.

### 1.3 Publish the existing 0.1.0 release

After this automation is pushed to `main`, run the workflow once for the existing release:

```bash
gh workflow run desktop-apt-repo.yml -f tag=v0.1.0
gh run list --workflow=desktop-apt-repo.yml --limit 5
gh run watch <run-id> --exit-status
```

Use the real run number from `gh run list` in place of `<run-id>`. The workflow downloads
`Sostenuto-0.1.0-linux-amd64.deb` from the published release, waits up to 30 minutes for the
release build to upload it if necessary, signs the metadata, checks the result with apt, and
deploys to GitHub Pages. Check the published files:

```bash
curl -fsSL https://brenttolentino.github.io/Sostenuto/dists/stable/InRelease | head -20
curl -fsSL https://brenttolentino.github.io/Sostenuto/sostenuto-archive-keyring.gpg \
  -o /tmp/sostenuto-archive-keyring.gpg
gpg --show-keys /tmp/sostenuto-archive-keyring.gpg
```

Also open the workflow run summary for the exact repository URL and key URL.

## 2. Mint setup (each user, once)

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://brenttolentino.github.io/Sostenuto/sostenuto-archive-keyring.gpg \
  | sudo tee /etc/apt/keyrings/sostenuto-archive-keyring.gpg >/dev/null
sudo chmod 0644 /etc/apt/keyrings/sostenuto-archive-keyring.gpg
echo "deb [arch=amd64 signed-by=/etc/apt/keyrings/sostenuto-archive-keyring.gpg] https://brenttolentino.github.io/Sostenuto stable main" \
  | sudo tee /etc/apt/sources.list.d/sostenuto.list >/dev/null
sudo apt update
sudo apt install sostenuto
```

- `arch=amd64` tells apt that this repository carries only amd64 packages; it avoids the
  harmless `Skipping acquire ... i386` notice on systems that have i386 enabled for other
  software.
- Sostenuto 0.1.0 was verified on Mint on 2026-12-25: `apt update` accepted the signed
  `InRelease`, and `apt-cache policy sostenuto` listed `0.1.0` from this repository. If 0.1.0 is
  already installed from the `.deb`, `apt install sostenuto` reports that it is already the
  newest version; it is now tracked by apt and later releases arrive through apt and Mint Update
  Manager. The first live upgrade through apt/Mint Update Manager will be verified with the next
  release.
- Future releases appear in Mint Update Manager and `sudo apt upgrade`; there is no need to
  download the `.deb` again.
- To remove the app only: `sudo apt remove sostenuto`. To also remove the repository:

```bash
sudo rm -f /etc/apt/sources.list.d/sostenuto.list \
  /etc/apt/keyrings/sostenuto-archive-keyring.gpg
sudo apt update
```

- The `signed-by=` path and `arch=amd64` are fixed in the source line; if the signing key is
  ever rotated, re-download `/etc/apt/keyrings/sostenuto-archive-keyring.gpg` with the `curl`
  command above.

## 3. How each release publishes

1. The owner publishes a normal (not pre-release) GitHub release for the tag `vX.Y.Z`.
2. `Desktop release (Linux)` builds and attaches the `.deb` and AppImage.
3. `Desktop APT repository` starts on the same release event, skips pre-releases, waits for
   `Sostenuto-X.Y.Z-linux-amd64.deb` to finish uploading, checks that the published repository is
   not newer than this version, builds `pool/main/s/sostenuto/` and `dists/stable/`, signs
   `InRelease` and `Release.gpg` with the `APT_GPG_*` secrets, verifies the result with `apt-get`,
   and deploys it to GitHub Pages. No manual step is needed after the one-time setup.
4. If a release was published as a pre-release and later promoted to a full release, run
   `gh workflow run desktop-apt-repo.yml -f tag=vX.Y.Z` to publish it manually.
5. Re-running the workflow for the same tag is safe: it rebuilds and redeploys the same version.
   Running it for an older tag is refused while a newer version is published (`repo-version.txt`).

## 4. Troubleshooting

- **`APT_GPG_PRIVATE_KEY is not set` or `failed to import APT_GPG_PRIVATE_KEY`:** check
  `gh secret list`; export the secret key with `--armor --export-secret-keys` and set the secret
  again. If the key file contains several secret keys, set `APT_GPG_KEY_ID` to one fingerprint.
- **`signing failed: Bad passphrase` or `can't get input`:** `APT_GPG_PASSPHRASE` is missing or
  does not match the key. Set it to the exact passphrase, or use a key without a passphrase.
- **`Get Pages site failed`:** enable Pages with **Source: GitHub Actions** (section 1.2).
- **`Timed out waiting for ...deb`:** check that `Desktop release (Linux)` succeeded and that the
  release has `Sostenuto-<version>-linux-amd64.deb`, then re-run this workflow.
- **`Could not check the published repository version` / HTTP 404:** wait a minute after the first
  deployment for Pages to propagate, then re-run. If Pages is disabled, enable it first. The
  workflow refuses to publish blindly when it cannot read `repo-version.txt`.
- **`refusing to downgrade`:** the dispatched tag is older than the version already published in
  `repo-version.txt`; publish a newer release instead.
- **apt reports `NO_PUBKEY` or "is not signed":** re-download the keyring, check the `signed-by=`
  path in `/etc/apt/sources.list.d/sostenuto.list`, then run `sudo apt update` and read the full
  message.
- **`N: Skipping acquire ... doesn't support architecture 'i386'`:** harmless; add `arch=amd64`
  to the source line as shown in section 2.

## 5. Security notes

- Keep the private key only in GitHub Actions secrets and an offline backup. Never commit it.
- The workflow token has `contents: read`, `pages: write` and `id-token: write`; it reads the
  release's `.deb` and deploys only the generated Pages artifact.
- Package authenticity comes from the GPG-signed `Release` metadata checked by apt against the
  downloaded keyring; HTTPS protects the first keyring download and package transport.
