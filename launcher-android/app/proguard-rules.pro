# Kipkit launcher R8 rules.
#
# The launcher loads nothing by name: no reflection, no ServiceLoader, no addJavascriptInterface.
# Libraries that do (WorkManager workers, Room, kotlinx-serialization, QuickJS JNI, Tink, OkHttp,
# androidx.webkit) ship consumer rules, so no keep rule is needed here.

# Keep file and line numbers in crash traces; the mapping file (kept next to the release APK)
# turns the obfuscated names back.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
