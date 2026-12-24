# VoxGuard AI (v0.1, not yet compiled or device-tested)
## Get the APK
Either upload this folder to a GitHub repo, open Actions > APK, and download `voxguard-debug`;
or run `bash fetch.sh` and open the folder in Android Studio.
## Phone setup
Install, allow microphone and notifications, record 5 samples, allow screen locking and
background app opening, then Start listening. On Samsung: Settings > Apps > VoxGuard AI > Battery > Unrestricted.
## Device tests
Owner and another person each say "Hey Vox, open YouTube" and "Hey Vox, lock my phone";
unknown app name; aeroplane mode; microphone denied; play back a recording of yourself.
## Limits
- No replay/anti-spoofing detection: a good recording of you will probably pass.
- No voice unlock: Android requires your biometric or PIN.
- Android may stop background microphone services; restart from the app.
## Not built yet
Custom commands, private mode, random challenge phrases, stored history, release signing,
separate screens and animation, instrumentation tests.
