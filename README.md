# Fork of Vanced MicroG

[![github](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/available/github_vector.svg)](https://github.com/DavidCGranger/MicroG/releases/latest)

![Build Status](https://github.com/DavidCGranger/MicroG/actions/workflows/build.yml/badge.svg)
[![Github All Releases](https://img.shields.io/github/downloads/DavidCGranger/MicroG/total.svg)](https://github.com/DavidCGranger/MicroG/releases) [![Github All Releases](https://img.shields.io/github/v/release/DavidCGranger/MicroG.svg)](https://github.com/DavidCGranger/MicroG/releases)

This fork fixes login on old versions of YouTube Vanced. It is unofficial: neither made nor endorsed by the microG
Project, Team Vanced or Google. Please do not report its problems to them.

Current releases also integrate support for older versions of Android. 
Credits go to https://gist.github.com/Smu1zel/b55551cab92141f13f5590b8c84ffefc!

It is built for Android 1.5 (API 3) and later, targets API 37, and has native libraries for armeabi,
armeabi-v7a, arm64-v8a, x86, x86_64, mips, mips64 and riscv64 (the 64-bit ones for 16 KB memory
pages too). Cast device discovery needs Android 4.1. Before Android 10, its own connections
(sign-in, check-in, push) use TLS 1.3 through the bundled Conscrypt, which also is what apps
get from its ProviderInstaller; before Android 3.0 the system WebView uses it too.
A release build makes an APK for each of them, a third of the size, and a universal one with all.

Apps from before Android 2.0, such as YouTube 1.4, ask another service for the account: `GoogleLoginService`,
which this app has too. Android 1.5 and 1.6 have no accounts of their own, so there this app keeps
them itself, and has a settings page of its own for them.

Google's sign-in page is shown in the WebView from Android 4.1 on. The robot check Google sometimes asks for needs
a newer one, which Android has from 5.0 on if its WebView was updated. On older Android, or where the check
or Google's rejection stops the sign-in, you sign in on another device in the same Wi-Fi: the old one shows an address and a
code; enter them on a newer phone with this microG (settings → Sign in another device), or open the
address in a computer's browser and follow the steps there. Only the sign-in's one-time token is sent,
encrypted with the code.

microG's own connections are the same on every Android version: HTTP/3 or HTTP/2 (OkHttp), TLS 1.3 (Conscrypt), host
names looked up over HTTPS at Google (and as the system does it where that is blocked), and Mozilla's root certificates
and lists of revoked ones, which it renews daily. All that comes from a project of its own, old-android:
`tools/libraries/build.sh` builds it from there, with Conscrypt in the package apps know
(`com.google.android.gms.org.conscrypt`) and the native code in one library, as Conscrypt and HTTP/3 need the same
BoringSSL. For a newer version of one, see its README, then run the script here. Their licenses are in `LICENSES/`. The app shows `NOTICE` and all licenses under
About → Licenses; a new library belongs in both `NOTICE` and `LICENSES/`.
What libraries and this app use of newer Android versions, `buildSrc/` replaces in the build; it also writes
the resources in the form Android 1.5 reads.

This fork will likely do ABSOLUTELY NOTHING for you. YouTube Vanced no longer works. The API has been shut down.

# Vanced MicroG

microG GmsCore is a FLOSS (Free/Libre Open Source Software) framework to allow applications designed for Google Play Services to run on systems, where Play Services is not available.

This fork tweaks MicroG to be usable by applications that require Google authentication such as Vanced.

## Notable changes

- No longer a system app
- Package name changed from `com.google.android.gms` to `com.mgoogle.android.gms` to support installation alongside the official MicroG
- Removed unnecessary features:
  - Ads
  - Analytics
  - Car
  - Droidguard
  - Exposure-Notifications
  - Feedback
  - Firebase
  - Games
  - Maps
  - Recovery
  - Registering app permissions
  - SafetyNet
  - Self-Check
  - Search
  - TapAndPay
  - Wallet
  - Wear-Api
  - Location (apps that ask are told it is not available)
  - Credentials (Smart Lock), auth proxy, usage reporting
- Removed the permissions these needed: none for storage, location or sync settings is left
- Logs name no accounts, tokens or message contents
