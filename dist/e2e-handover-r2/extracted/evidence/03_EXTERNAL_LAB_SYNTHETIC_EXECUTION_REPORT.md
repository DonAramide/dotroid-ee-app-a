# External LAB synthetic execution

`LAB_SYNTHETIC_EXECUTION_ENABLED` is a `BuildConfig` boolean. Default is false. Debug builds can set it with `-Pdotroid.lab.synthetic.enabled=true`. The release build type forces false. `EeHostApplication` passes the flag into `PaymentOrchestrator` and still requires `PAYMENTS_DISABLED=true`.

`submit` returns `PAYMENTS_DISABLED` (2004) when payments are disabled and any of these is false:

- lab synthetic flag on
- caller has `PAYMENT_SUBMIT`
- primary processor is `MOCK_PROCESSOR` (blank primary is treated as that id)
- secondary processor is blank or `MOCK_PROCESSOR`
- merchant and terminal are in the caller allow-lists

When that path is allowed, submit accepts, issues a launch token, and runs `MOCK_PROCESSOR` on a daemon executor. Completed synthetic display text is prefixed with `[LAB]`. `getServiceInfo().paymentsDisabled` stays true. `productionQualifiedCapabilities` stays empty. With the flag on, `MOCK_PROCESSOR` is reported `available=true` and `syntheticOnly=true`. With the flag off and payments disabled, that processor is not available.

`runSynthetic` calls only the router entry `MOCK_PROCESSOR`, and only if that adapter reports `syntheticOnly`. Names such as `NIBSS`, `Interswitch`, `KIMONO`, and `REXCONNECT` do not get a processor call. While payments are disabled they fail the early gate. There is no live NIBSS or Interswitch adapter in this path.

`gradle.properties` does not set `dotroid.lab.synthetic.enabled`, so a normal debug install still rejects external submit with `PAYMENTS_DISABLED` until an explicit rebuild.
