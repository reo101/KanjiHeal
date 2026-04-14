# KanjiHeal

Minimal Android `ACTION_PROCESS_TEXT` app that forwards selected text to
KanjiDamage, implemented with `clj-android`.

## Development

```bash
nix develop
gradle wrapper
./gradlew assembleDebug
```

Open Android Studio through the Nix wrapper so it sees the same SDK path:

```bash
nix run .#android-studio-kanjiheal
```
