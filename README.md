# Hydra Browser (`com.securebrowser.hydra`, v2.4)

Android System WebView browser in Kotlin with Jetpack Compose, multi-profile cookie isolation, built-in WireGuard VPN (`GoBackend`), ad-blocking, userscripts, shared Home Pins, unified Light/Dark UI theme, and reliable background MediaStore downloads.

## Build APK on GitHub Actions

1. Push this project to a GitHub repository.
2. Open the **Actions** tab in GitHub and select **Build Hydra Browser APK** (it runs automatically on pushes to `main`/`master`, or click **Run workflow** manually).
3. Once the workflow finishes, scroll to **Artifacts** on the run page and download:
   - `HydraBrowser-v2.4-release-apk` (installable Release APK)
   - `HydraBrowser-v2.4-debug-apk` (installable Debug APK)

### Optional: Use Your Own Permanent Signing Key (for In-Place Upgrades)

By default, the workflow generates a fresh signing key on the GitHub runner so your first build succeeds with zero setup. To sign every release with the same key so future APKs upgrade cleanly without uninstalling, add these three **Repository Secrets** under **Settings → Secrets and variables → Actions**:

- `SIGNING_KEYSTORE_BASE64`: Base64-encoded `.jks` keystore containing key alias `upload`
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password for alias `upload`

### Automatic GitHub Releases

Push a version tag such as `v2.4` to automatically attach the built APKs to a GitHub Release:

```bash
git tag v2.4
git push origin v2.4
```
