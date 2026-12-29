# Keep Android components declared in AndroidManifest.xml
-keep public class ir.aryanmedia.yado.YadoApp { *; }
-keep public class ir.aryanmedia.yado.MainActivity { *; }

# Keep Cafe Bazaar In-App Billing v3 AIDL Binder interfaces
-keep class com.android.vending.billing.** { *; }

# Preserve annotations and generic signatures where needed
-keepattributes *Annotation*,Signature,InnerClasses

# Strip debug/verbose logs from commercial release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
