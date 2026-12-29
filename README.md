# Axiom — Offline JEE Study & On-Device AI Companion

100% offline Kotlin + Jetpack Compose Android app with zero internet permissions, offline ZIP HTML chapter serving, a hovering draggable AI orb powered by native `llama.cpp` JNI (zero-copy `mmap` directly from device storage), and a built-in BM25 RAG engine.

## Quick Setup with GitHub Actions
1. Place `extract-app.yml` and `build-apk.yml` into `.github/workflows/` in your GitHub repository.
2. Upload `axiom-jee-app.zip` to the repository root.
3. Run **Actions → Extract App from ZIP** to unpack the project cleanly into your repo.
4. Run **Actions → Build Axiom APK** manually, or edit and push `track.json` anytime to trigger an automatic APK build.

## Study ZIP Structure
Axiom supports either an explicit `manifest.json` at the ZIP root:
```json
{
  "chapters": [
    { "subject": "Chemistry", "title": "Chemical Bonding", "subtitle": "VSEPR & MOT", "path": "Chemistry/Chemical_Bonding/index.html" }
  ]
}
```
or automatic folder discovery (`<Subject>/<Chapter>/index.html` or `<Subject>/<Chapter>.html`).
