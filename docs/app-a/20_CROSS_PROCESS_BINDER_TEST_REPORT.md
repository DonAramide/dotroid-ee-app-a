# 20 — Cross-process Binder test report

**Executed:** none.

`adb` is installed. `emulator` is not installed. No Android system image and no running device were available. App B is not installed.

`CrossProcessProbeTest` is compiled with UI Automator for a later run. It refuses to treat this process as `com.dotroid.ee`, and it skips visual checks when that package is absent. Skipping is not a pass of App B's UI.

A mocked Binder was not used as a substitute.
