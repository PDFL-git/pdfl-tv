# objets lus depuis le serveur PDFL (JSON) : garder noms et constructeurs
-keep class fr.pdfl.tv.data.** { *; }
-keep class fr.pdfl.mobile.data.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
# décodeur FFmpeg (appelé depuis le code natif)
-keep class androidx.media3.decoder.ffmpeg.** { *; }
