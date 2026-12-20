# TruX Launcher

The launcher is a minimal `HOME`/`DEFAULT`/`CAR_DOCK` activity.

## AOSP replacement

1. Place the module under `packages/apps/TruXLauncher`.
2. Add `TruXLauncher` to `PRODUCT_PACKAGES` for the target.
3. Use `overrides: ["Launcher3"]` in the module so AOSP Launcher3 is not packaged alongside it.
4. Add the target to `Settings > Apps > Default apps > Home app` once, or set it as the default through the product build.

## Verification

```text
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell am start com.togg.trux.launcher/.TruXLauncherActivity
adb logcat | grep -i launcher
```
