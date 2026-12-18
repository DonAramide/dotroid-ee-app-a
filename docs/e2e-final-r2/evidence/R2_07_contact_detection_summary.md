# R2.7 physical contact detection summary (MP45P HE8558H000567, adapter rr01 e177645d)
| Run | Window | Slot state at open | Operator action | ICC result |
|---|---|---|---|---|
| 1 | 22:25:58-22:26:43 (45s) | card pre-inserted | none | isExist=true; reset/ATR failed x197 |
| 2 | 22:38:57-22:39:42 (45s) | empty | card inserted fully (operator-confirmed); adb transport dropped ~22:39:23 | no presence |
| 3 | 22:45:29-22:46:29 (60s) | empty | card NOT inserted (operator-confirmed) - negative control | no presence (correct) |
| 4 | 22:48:35-22:49:20 (45s) | card pre-inserted | none | isExist=true after 112 ms; reset/ATR failed x144 |
Session lifecycle (open, status, startDetection, cancelDetection, safeCleanup, release) PASS in all runs.
Card provenance: operator answer 'Other' (not confirmed known-good).
