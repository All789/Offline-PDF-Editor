# Release R8 / ProGuard rules for Offline PDF Editor

# Keep PdfBox-Android and FontBox classes (used via reflection/resources for PDF parsing & font embedding)
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**

# Keep Google Mobile Ads SDK classes
-keep class com.google.android.gms.ads.** { *; }
-keep public class com.google.android.gms.ads.internal.client.** { *; }
-dontwarn com.google.android.gms.ads.**
