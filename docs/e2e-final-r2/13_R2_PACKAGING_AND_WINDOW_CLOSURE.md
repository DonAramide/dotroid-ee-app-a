# 13 — R2 Packaging and Synthetic Window Closure

Date: 2026-12-18

## Package `dist/e2e-final-r2/`

| File | SHA-256 | Signer | Installed on device |
|------|---------|--------|---------------------|
| `apk/app-a-lab-debug.apk` | `e2f4fc40611008d8484e072435ba5f8982fcc290ac87d29984390c01ba137d60` | `da2fed50…` | identical |
| `apk/app-a-lab-debug-androidTest.apk` | `02d1fdcf06a049736b6997ee0e181312d074a048a430ad3630e7134fca7d177e` | `da2fed50…` | identical |
| `apk/app-a-untrusted-debug.apk` | `547ebcfc1cbedd5da4c019dc6ea902c431bef79eeaf6b3f1a56239c0386f1553` | `da2fed50…` | identical |
| `apk/app-a-untrusted-debug-androidTest.apk` | `09f76823eb45de6404b6be27e071d79a47519f6546a345fa94ff03c95460c38c` | `da2fed50…` | identical |
| `apk/ee-adapter-topwise-0.4.0-phase3c3-rr01-lab.apk` | `e177645da899dd4e656490907d51abdec052175f8f42aced4025418e8f1f51f2` | `7a9ff20e…` | identical |
| App B `com.dotroid.ee` (not repackaged; from r2 bundle) | `8b059f0a534cec52a039eab0304cd3c7c55ab597ae212a2cf2c8cfd834c14a6a` | `da2fed50…` | identical |

The package also holds `docs/` (this report set and evidence) and `SHA256SUMS.txt`. It contains no
keystores, private keys, signing passwords, card data, production credentials or launch-token values.
Source commits: App A `r2/final-e2e-qualification` (see the register), App B `1423f8b` + `7d1ac6a`,
adapter `72f0288` + LAB digest property.

## Synthetic window closure

Result: **NOT CLOSED — blocked on RR-03.**

LAB synthetic execution in App B is a build-time flag (`LAB_SYNTHETIC_EXECUTION_ENABLED`,
`-Pdotroid.lab.synthetic.enabled`). It cannot be switched off at runtime, and App A may not patch
App B. Closing the window requires an owner-approved App B LAB build with the flag off, signed with
the same key and installed in place (`adb install -r`, data kept). After that, App A reruns t03 and
expects `REJECTED PAYMENTS_DISABLED`.

Until then the window stays open on the LAB device only. Production gates are unchanged:
`PAYMENTS_DISABLED=true`, `CARD_PRESENT_ENABLED=false`, `PRODUCTION_QUALIFIED=false`.
