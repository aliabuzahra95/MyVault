# MyVault

The authoritative Android project is `/Users/aliah/Desktop/Current Projects/MyVault`. Open this folder in Android Studio, Codex, or Antigravity. Its independent Git repository is stored in the folder's own `.git` directory.

- Before editing, confirm the Git root with `git rev-parse --show-toplevel`, inspect `git status --short --branch`, and review `git log -5 --oneline` and any recent MyVault branches. Preserve uncommitted and concurrent work.
- Use this project for MyVault development. Treat older MyVault checkouts as recovery copies. Keep separate Android applications and their repositories untouched.
- Preserve the Android application ID `com.myvault.app`, the established release-signing identity, and user data compatibility.
- Keep `local.properties`, `app/google-services.json`, signing credentials, and the keystore out of Git. See [the README](README.md) for local build and signing instructions.
