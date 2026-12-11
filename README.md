# මගේ ඉපැයීම් • Income Balance

ශ්‍රී ලංකාවේ බැංකු SMS මගින් ආදායම්/වියදම් ස්වයංක්‍රීයව සටහන් කරන, Max Advertising project ගෙවීම් කළමනාකරණය කරන Android app දෙකක්.

| App | Package | APK | කාර්යය |
|---|---|---|---|
| **මගේ ඉපැයීම්** (personal) | `com.incomebalance.personal` | `මගේ ඉපැයීම්.apk` | බැංකු SMS, ආදායම්/වියදම්, Max projects, වෙනත් ආදායම්, PDF reports |
| **කලුමල්ලිගෙ පඩිපත** (agency) | `com.maxadvertising.padipata` | `කලුමල්ලිගෙ පඩිපත.apk` | සියලු Max projects (මාස අනුව), **ගෙවා ඇති මුදල** / **ගෙවිය යුතු මුදල**, ගෙවීම් සටහන් කිරීම |

## ප්‍රධාන විශේෂාංග

### Personal app
- බැංකු SMS ස්වයංක්‍රීයව කියවා ලැබීම් (income) සහ ගෙවීම් (expense) වෙන් කර සටහන් කිරීම.
- ආරම්භක බැංකු ශේෂය සැකසීම. පෙන්වන ශේෂය = ආරම්භක ශේෂය + ලැබීම් − ගෙවීම්.
- Manual ආදායම්/වියදම් එකතු කිරීම.
- Max Advertising sub-orders මාසික වගු ලෙස: **දිනය | විස්තරය | මිල**. Project එකක් එකතු කිරීම, වෙනස් කිරීම සහ ඉවත් කිරීම (මෙය agency app එකටත් යාවත්කාලීන වේ).
- එක් එක් project එකට ලැබෙන මුදල **වෙන් වෙන්ව** නොසලකයි. ආයතනයේ අයිතිකරු මාසෙකට වරක් ගෙවන මුදල් **ගෙවීම්** ලෙස සටහන් වේ; තහවුරු වූ ගෙවීම් `මුළු ඇණවුම් − ලැබුණා = ඉතිරි` ලෙස ගණනය කරයි.
- පැරණි project වාර්තා (2025.07 සිට) spreadsheet එකෙන් එකවර ආයාත වේ — project 118ක්, **මුළු ඇණවුම් Rs. 271,500**, **ලැබුණා Rs. 213,700**, **ඉතිරි Rs. 57,800**. ආයතනයට මේ එකතුව පෙනේ.
- වෙනත් ආදායම් වෙන වෙනම මාසික වගු ලෙස.
- මාස 6ක ආදායම්/වියදම් ප්‍රවණතා, වියදම් වර්ග, Max ලැබුණු ගෙවීම් සහ PDF වාර්තා (save/share).
- දත්ත phone එකේම SQLite database එකේ. බැංකු දත්ත cloud එකට නොයයි.

### Agency app
- ඔබ share කළ Max projects පමණක් පෙන්වයි — මුල් පිටුවේ **මේ මාසයේ** projects පමණක්, **projects** tab එකේ සියලු වසරේ projects මාස අනුව (මාසික එකතුව සමඟ).
- මුල් පිටුවේ විශාල කාඩ්පත් දෙක: **ගෙවා ඇති මුදල** සහ **ගෙවිය යුතු මුදල** (උදා: Rs. 213,700 / Rs. 57,800). Personal app එකේ ගෙවීමක් තහවුරු කළ විට දෙකම යාවත්කාලීන වේ.
- **ගෙවීමක් සටහන් කරන්න** මගින් ඔබ දුන් මුදල (lump sum) සටහන් වේ. එය `තහවුරු කරන්න` ලෙස පෙනේ; personal app එකේ බැංකු SMS එකෙන් තහවුරු කළ පසු `ලැබුණා` වී ගෙවිය යුතු මුදලෙන් අඩු වේ.
- Project එකකට වෙන වෙනම "ගෙව්වා" සලකුණු නොකෙරේ — project ගානට ගෙවීමක් නොලැබෙන නිසාය.
- Personal ගේ බැංකු ශේෂය, ගනුදෙනු, වියදම් හෝ වෙනත් ආදායම් **කිසිවක්** agency app එකට නොයයි.
- **දැනුම්දීම් (notifications):** personal ගේ අලුත් Max project එකක් එකතු වූ විට වහාම phone notification එකක් ලැබේ. App වැසී ඇති විටත් දැනගන්නා ලෙස දෙවිනාඩි 15කට වරක් (Android අවම interval) background පරීක්ෂාවක් සිදුවේ. පළමු install සහ particular project ගැන දැන්වීමෙන් පසු නැවත නැවත දැනුම් නොදෙයි.

## APK ලබාගැනීම

### GitHub Actions මගින් (නිර්දේශිත)
1. මේ folder එක GitHub repository එකකට push කරන්න.
2. **Actions → Build Income Balance APKs → Run workflow**.
3. Build අවසන් වූ පසු **income-balance-apks** artifact එක download කරන්න.
4. එහි `මගේ ඉපැයීම්.apk` සහ `කලුමල්ලිගෙ පඩිපත.apk` ඇත.

Workflow එක: `.github/workflows/build-apks.yml`

### Local build

**අවශ්‍යතා:** JDK 17 හෝ 21, Android SDK Platform 35, Build Tools 35.0.0.

```bat
set JAVA_HOME=C:\Program Files\Java\jdk-21
set ANDROID_HOME=D:\android-sdk
gradlew.bat :core:testDebugUnitTest :personal:assembleDebug :agency:assembleDebug
```

Output:
- `personal/build/outputs/apk/debug/personal-debug.apk`
- `agency/build/outputs/apk/debug/agency-debug.apk`

## පළමු වරට සැකසීම
1. Personal APK එක install කර ආරම්භක බැංකු ශේෂය ඇතුළත් කරන්න.
2. **SMS අවසරය** ලබා දෙන්න. (Android Settings → Apps → මගේ ඉපැයීම් → Permissions → SMS)
3. අවශ්‍ය නම් Settings → **SMS නැවත scan** මගින් setup කළ පසු ලැබුණු බැංකු SMS නැවත ආයාත කරන්න.
4. Max project එකක් Business → Max ඇණවුම් → **project එකතු කරන්න** මගින් එකතු කරන්න (දිනය, විස්තරය, මිල).
5. Agency APK එක install කරලා **දැනුම්දීම් අවසරය** ලබා දෙන්න. ඊට පසු personal app එකේ project එකක් එකතු කළ විට agency phone එකට notification එක ලැබේ.
6. ආයතනයේ අයිතිකරු ගෙවීමක් කළ විට Agency එකේ ගෙවීම් tab එකේ **ගෙවීමක් සටහන් කරන්න** ඔබන්න. Personal එකේ Home/Business හි **තහවුරු කිරීමට ඇති ගෙවීම්** ලෙස පෙනේ.
7. Personal එකේ **තහවුරු** ඔබා ගැළපෙන බැංකු SMS එක තහවුරු කරන්න. එවිට **ලැබුණා** වැඩි වී **ඉතිරි** අඩු වේ; agency app එකේ **ගෙවා ඇති** සහ **ගෙවිය යුතු** කාඩ්පත් යාවත්කාලීන වේ.
8. ගෙවීමක් SMS එකෙන් තහවුරු නොකළහොත් Business → **ගෙවීමක් එකතු කරන්න** මගින් අතින් සටහන් කර තහවුරු කරගන්න.

## තාක්ෂණය
- Kotlin + Jetpack Compose Material 3
- Multi-module Gradle: `core`, `personal`, `agency`
- compileSdk/targetSdk 35, minSdk 26
- Local SQLite (`SQLiteOpenHelper`)
- Shared JSON cloud: `https://superjsonblob.com` (free, no account)
- PDF: Android `PdfDocument` + FileProvider

## Cloud සහ පෞද්ගලිකත්වය — වැදගත්

Shared cloud එකේ ඇත්තේ **Max projects සහ ඒවාට ලැබුණු ගෙවීම් පමණි**:

```
projects[]: id, date, description, amount, imported, deleted, updatedAt, createdAt
payments[]: id, date, amount, note, verified, createdBy (ME/OWNER), verifiedAt, deleted, updatedAt, createdAt
```

Project එකක් හෝ ගෙවීමක් ඉවත් කළ විට `deleted: true` ලෙස cloud එකට යයි, එවිට agency app එකෙනුත් ඉවත් වේ. අලුත් වාර්තා තීරණය කරන්නේ `updatedAt` මගිනි.

**කිසිවිටෙකත් upload නොවන දේ:** බැංකු SMS පෙළ, බැංකු ශේෂය, ගනුදෙනු, වියදම්, වෙනත් ආදායම්, PDF.

භාවිතා කරන free JSON service එකේ authentication නැත. Blob URL එක දන්නා ඕනෑම අයෙකුට එය කියවීමට/වෙනස් කිරීමට හැක. එබැවින්:
- Blob ID/URL එක public place එකක share නොකරන්න.
- මෙය banking-grade security එකක් නොවේ; ගෙවීම් තහවුරු කිරීම සඳහා පමණක් භාවිතා කරන්න.
- වඩාත් ආරක්ෂිත අවශ්‍යතා ඇත්නම් Firebase/Supabase වැනි authenticated backend එකකට මාරු වන්න.

Cloud blob ID එක `core/src/main/java/com/incomebalance/core/CloudStore.kt` තුළ ඇත. App දෙකම එකම ID එක භාවිතා කරයි.

## සීමාවන්
- SMS parser එක ශ්‍රී ලංකාවේ ප්‍රධාන බැංකු formats කිහිපයක් සඳහා පොදු රටා භාවිතා කරයි. සියලුම බැංකු/භාෂා formats 100% නිවැරදි නොවිය හැක.
- Bank SMS එකක් හඳුනාගැනීමට නොහැකි නම් එය Messages tab එකේ පෙනේ; manual ගනුදෙනුවක් ලෙස එකතු කළ හැක.
- Cloud sync සඳහා internet අවශ්‍යයි. Offline දත්ත local database එකේ රැඳේ.
- App දෙක එකම device එකේ හෝ වෙන වෙනම device දෙකක install කළ හැක.
- Google Play Store එකේ SMS permissions සීමා නිසා මෙය sideload/APK ලෙස භාවිතා කිරීමට සැලසුම් කර ඇත.

## ගැටලු විසඳීම

**SMS සටහන් නොවේ:** Settings → SMS අවසරය පරීක්ෂා කරන්න. ඉන්පසු **SMS නැවත scan**. බැංකු sender ID එක සහ SMS එකේ `LKR`/`Rs.` මුදලක් තිබේද බලන්න.

**Sync නොවේ:** internet connection එක සහ cloud service එක available ද බලන්න. Top bar එකේ refresh ඔබන්න. දත්ත local එකේ ආරක්ෂිතයි.

**Agency app එකේ project නැත:** Personal app එකේ project එක save වී sync වී ඇත්නම්, agency app refresh කරන්න. මුල් පිටුවේ පෙන්වන්නේ **මේ මාසයේ** projects පමණි — මීට පෙර මාසවල projects **projects** tab එකේ බලන්න.

**Notification නොලැබේ:** Agency app එකේ Android Settings → Apps → කලුමල්ලිගෙ පඩිපත → Notifications → **Project ගෙවීම්** channel එක on ද බලන්න. Battery saver/background restriction තිබෙන අවස්ථාවල background පරීක්ෂාව ප්‍රමාද විය හැක; app එක open කළ විට සහ refresh කළ විට වහාම දැනුම් දෙයි.

**APK install නොවේ:** Android Settings → Install unknown apps → file manager/browser එකට අවසර දෙන්න. Android 8+ අවශ්‍යයි.

## ගොනු ව්‍යුහය
```
core/       shared models, SMS parser, cloud, money/date
personal/   personal app (SMS, SQLite, PDF, UI)
agency/     agency app (shared projects/payments only)
.github/workflows/build-apks.yml
```

## ආරක්ෂක සටහන
මෙය පෞද්ගලික මූල්‍ය සටහන් app එකකි; bank API එකක් හෝ ගෙවීම් gateway එකක් නොවේ. ගෙවීම් සිදු කරන්නේ බැංකු app/ATM මගිනි. තහවුරු කිරීම SMS සාක්ෂිය මත පමණි.
"# income-management-app" 
