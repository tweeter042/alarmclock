# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.tweeter042.alarmclock.**$$serializer { *; }
-keepclassmembers class io.github.tweeter042.alarmclock.** {
    *** Companion;
}
# Room
-keep class * extends androidx.room.RoomDatabase
# OkHttp / osmdroid
-dontwarn okhttp3.**
-dontwarn org.osmdroid.**

# R8 full mode keeps no default constructor for a "-keep class" rule without members, and a class
# that is never instantiated in code loses its constructors and supertypes. The rules below cover
# the classes libraries create by name with Class.forName(name).newInstance().

# Glance (feature:widgets): actionRunCallback<T>() puts the ActionCallback's class name into the
# widget's PendingIntent and Glance creates the callback from it when a widget button is tapped.
# Glance's own rule keeps only the class.
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    <init>();
}
# Glance stores each receiver's GlanceAppWidget class name and updateAll() looks widgets up by it:
# keep the names stable across app updates.
-keepnames class * extends androidx.glance.appwidget.GlanceAppWidget

# ML Kit (feature:missions: barcode, photo and handwriting missions) discovers its components from
# manifest meta-data and creates each ComponentRegistrar through its no-argument constructor. The
# rule shipped with firebase-components 16.1.0 keeps only the classes.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
