# 08_APP_B_LAB_RELEASE_MANIFEST

| Field | Value |
|-------|-------|
| applicationId | com.dotroid.ee |
| versionName | 0.5.0-e32 |
| versionCode | 1 |
| sourceBranch | feat/ee-payment-engine |
| sourceCommit | 537c6b39df8c5f86dc0b4317984cd758f8f11d57 |
| workingTree | dirty (SensitiveDataGuard + SETTINGS/UPDATES launch remediation) |
| protocol | DOTROID_PAYMENT_IPC v1.1 / 1001 |
| buildVariant | debug (LAB) |
| minSdk | 26 |
| targetSdk | 34 |
| apkSha256 | 7443cdadfdb4124f065d8150d3d2643baeaf9a0f4ea5f20e321087357ffa5d91 |
| signerSha256 | da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c |
| adapterCompatibility | 0.4.0-phase3c3 COMPATIBLE |
| LAB capabilities | three-plane bind; token-gated PAY/SETTINGS/UPDATES; synthetic mock isolated |
| productionGates | PAYMENTS_DISABLED=true; CARD_PRESENT_ENABLED=false; PRODUCTION_QUALIFIED=false |
| installationClass | OWNER_DECISION_REQUIRED if device signer unknown; COMPATIBLE_IN_PLACE_UPDATE when device uses same Android Debug cert |
