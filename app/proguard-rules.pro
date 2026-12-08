# objets lus depuis le serveur Jellyfin (JSON) : garder noms et constructeurs
-keep class fr.pdfl.tv.data.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
# WebView des bandes-annonces
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
