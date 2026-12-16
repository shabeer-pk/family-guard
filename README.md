# Family Guard: Android Parental Control (Phase 1 + 2)

വീട്ടിലെ കുട്ടികളുടെ Android ഫോണുകൾ parent-ന്റെ ഫോണിൽ നിന്ന് കാണാനും നിയന്ത്രിക്കാനുമുള്ള app.

```
┌──────────────────┐        ┌────────────────────┐        ┌───────────────────────┐
│  parent-app      │ ◄────► │  Firebase          │ ◄────► │  child-app (Kotlin)   │
│  (Flutter)       │        │  Auth + Firestore  │        │  കുട്ടിയുടെ ഫോണിൽ      │
└──────────────────┘        └────────────────────┘        └───────────────────────┘
```

## ഇപ്പോൾ ഉള്ള features
| Feature | എവിടെ |
|---|---|
| ഓരോ app-ഉം ഇന്ന് എത്ര സമയം ഉപയോഗിച്ചു (5 മിനിറ്റ് കൂടുമ്പോൾ update) | Parent app → ഉപയോഗം tab |
| പഴയ ദിവസങ്ങളിലെ ഉപയോഗം (‹ › arrows) | ഉപയോഗം tab |
| ആകെ screen time | ഉപയോഗം tab |
| App-wise ദിവസ പരിധി (15 മിനിറ്റ് മുതൽ 3 മണിക്കൂർ വരെ). പരിധി കഴിഞ്ഞാൽ app lock ആകും | App-ൽ tap ചെയ്യുക |
| ഒരു app പൂർണ്ണമായി block ചെയ്യൽ | App-ൽ tap ചെയ്യുക |
| ഫോൺ മുഴുവൻ pause ചെയ്യൽ (call, SMS ഒഴികെ) | നിയന്ത്രണം tab |
| Bedtime schedule (ഉദാ: രാത്രി 9:30 മുതൽ രാവിലെ 6:30 വരെ) | നിയന്ത്രണം tab |
| Install ചെയ്ത app-കളുടെ list | നിയന്ത്രണം tab |
| കുട്ടി Usage Access ഓഫ് ചെയ്താൽ parent-ന് ⚠️ warning | ഫോണുകളുടെ list |
| Uninstall തടയൽ, Safe mode തടയൽ | Device Owner ആക്കിയാൽ തനിയെ |
| ദൂരെ നിന്ന് Family Guard നീക്കം ചെയ്യൽ | നിയന്ത്രണം tab |

കുട്ടിയുടെ ഫോണിൽ എപ്പോഴും ഒരു notification കാണും: *"ഈ ഫോണിലെ app ഉപയോഗം parent നിയന്ത്രിക്കുന്നു"*. പരിധി കഴിഞ്ഞാൽ കുട്ടിക്കും notification കിട്ടും. ഇത് മനഃപൂർവം ഇങ്ങനെ വെച്ചതാണ് (ഒളിച്ചുള്ള monitoring അല്ല).

**അടുത്ത phase (ഇനി ചെയ്യാനുള്ളത്):** സന്ദർശിച്ച websites (VPN/DNS വഴി), adult site block, YouTube Restricted Mode, "കൂടുതൽ സമയം ചോദിക്കൽ" button, weekly report.

---

## Setup (ഒരു തവണ ചെയ്താൽ മതി)

### 1. Firebase project ഉണ്ടാക്കുക (സൗജന്യം)
1. https://console.firebase.google.com → **Add project**.
2. **Authentication → Sign-in method → Email/Password** enable ചെയ്യുക.
3. **Firestore Database → Create database** (production mode, region `asia-south1` (Mumbai)).
4. Firestore → **Rules** tab → ഈ repo-യിലെ `firestore.rules` ഉള്ളടക്കം paste ചെയ്ത് **Publish**.
5. Project settings → **Add app → Android** → package name `com.familyguard.child` →
   `google-services.json` download ചെയ്ത് `child-app/app/` folder-ൽ ഇടുക.

### 2. Parent app (നിങ്ങളുടെ ഫോണിൽ)
Flutter install ചെയ്തിരിക്കണം (https://docs.flutter.dev/get-started/install).
```bash
cd parent-app
flutter create . --platforms=android --org com.familyguard   # android/ folder ഉണ്ടാക്കും
dart pub global activate flutterfire_cli
flutterfire configure            # Firebase project തിരഞ്ഞെടുക്കുക → lib/firebase_options.dart ഉണ്ടാകും
flutter run                      # നിങ്ങളുടെ ഫോൺ USB-യിൽ connect ചെയ്ത്
```
App തുറന്ന് **"പുതിയ account ഉണ്ടാക്കുക"** അമർത്തുക. ഇതേ email/password ആണ് കുട്ടികളുടെ ഫോണിലും ഉപയോഗിക്കേണ്ടത്.

### 3. Child app build ചെയ്യുക
Android Studio-യിൽ `child-app` folder തുറക്കുക, അല്ലെങ്കിൽ:
```bash
cd child-app
./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
```

### 4. കുട്ടിയുടെ ഫോണിൽ install ചെയ്യുക (computer + USB cable വേണം)
App block ചെയ്യാൻ child app **Device Owner** ആകണം. ഫോണിൽ ഒരു account-ഉം (Google account ഉൾപ്പെടെ) ഇല്ലാത്തപ്പോൾ മാത്രമേ ഇത് ചെയ്യാൻ പറ്റൂ.

1. ഫോൺ **factory reset** ചെയ്യുക. Setup സമയത്ത് **Google account-ൽ sign in ചെയ്യരുത് (Skip)**.
2. Settings → About phone → **Build number 7 തവണ tap** ചെയ്യുക → Developer options → **USB debugging ON**.
3. Computer-ൽ (Android platform-tools വേണം):
   ```bash
   adb install app-debug.apk
   adb shell dpm set-device-owner com.familyguard.child/.AdminReceiver
   ```
   `Success: Device owner set to package ...` എന്ന് വന്നാൽ ശരിയായി.
4. ഇനി Google account ചേർക്കാം, Play Store-ൽ നിന്ന് app-കൾ install ചെയ്യാം.
5. **Family Guard** app തുറക്കുക:
   - Parent email/password കൊടുത്ത് sign in ചെയ്യുക, ഫോണിന്റെ പേര് കൊടുക്കുക (ഉദാ: "Ammu's phone").
   - **Usage Access അനുവദിക്കുക** അമർത്തി Family Guard ON ചെയ്യുക.
   - മൂന്നും ✅ ആയെന്ന് ഉറപ്പാക്കുക.
6. USB debugging **OFF** ചെയ്യുക.

Parent app-ൽ ഫോൺ ഏകദേശം 1 മിനിറ്റിനുള്ളിൽ കാണാം.

> Factory reset ചെയ്യാൻ പറ്റില്ലെങ്കിൽ: Device Owner ഇല്ലാതെയും **usage monitoring** പ്രവർത്തിക്കും. പക്ഷേ **block, limit, uninstall തടയൽ** എന്നിവ നടക്കില്ല.

---

## അറിഞ്ഞിരിക്കേണ്ട കാര്യങ്ങൾ
- **Time limit** ഓരോ 30 സെക്കൻഡിലും check ചെയ്യുന്നു. Parent എന്തെങ്കിലും മാറ്റിയാൽ ഉടനെ (ഫോൺ online ആണെങ്കിൽ) നടപ്പാകും. Offline ആണെങ്കിലും അവസാനം കിട്ടിയ rules നടപ്പാക്കും.
- Block ചെയ്ത app ഫോണിൽ grey നിറത്തിൽ കാണും. തുറക്കാൻ നോക്കിയാൽ "App paused" എന്ന് കാണിക്കും.
- **Phone, SMS, Settings, Family Guard** എന്നിവ ഒരിക്കലും block ആകില്ല (എമർജൻസി ആവശ്യങ്ങൾക്ക്).
- കുട്ടി Settings-ൽ പോയി Usage Access ഓഫ് ചെയ്താൽ ഉപയോഗ data വരില്ല, പക്ഷേ parent app-ൽ ⚠️ warning കാണിക്കും.
- ഉപയോഗ data ദിവസം തിരിച്ച് Firestore-ൽ സൂക്ഷിക്കുന്നു. ഒരു കുടുംബത്തിന് Firebase free tier ധാരാളം മതി.

## Folder structure
```
child-app/   Kotlin Android app (കുട്ടിയുടെ ഫോണിൽ)
  MonitorService.kt   എപ്പോഴും run ചെയ്യുന്ന service: usage അളക്കുന്നു, rules നടപ്പാക്കുന്നു
  UsageCollector.kt   UsageStatsManager വഴി ഓരോ app-ന്റെയും സമയം
  PolicyEnforcer.kt   Device Owner വഴി app suspend/unsuspend
  CloudSync.kt        Firestore upload, parent rules കേൾക്കൽ
  Policy.kt           Parent rules-ന്റെ model (limits, block, bedtime)
parent-app/  Flutter app (parent-ന്റെ ഫോണിൽ)
firestore.rules       ഒരു കുടുംബത്തിന്റെ data മറ്റാർക്കും കാണാൻ പറ്റില്ല
```
