# AndaXin Beta 0.9.73 — SMS Login

APK: `AndaXin-0.9.73-beta-sms.apk`

SHA-256: `59551fb51edaea4ce3e89ca33bc58be0993a37b399b308ac6edaf5d7d5ff1de5`

Package: `com.andaxin.beta`; version: `0.9.73-beta-sms` (versionCode 213); Stable remains versionCode 212. The Beta app installs alongside Stable.

This R8-minified release is signed with the same local Android debug certificate as Beta 0.9.73 API Workbench; its certificate SHA-256 is `f40e0c29c729e680ca523f63d572ca48204fa2c461c485b3050d5b1c4d65d26a`. This preserves in-place Beta updates.

SMS login is under Login → “验证码登录”. Enter the mobile number bound to the official-version account, tap “获取验证码”, then enter the six-digit code. The button observes a 120-second resend cooldown. Password login remains available. The OTP is posted using the official protocol and is not saved.

No real SMS service was triggered for this build; protocol verification uses synthetic offline HTTP responses only.
