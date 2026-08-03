# Project-specific R8 rules, layered on proguard-android-optimize.txt.
#
# Most of what this app needs already arrives as consumer rules from the
# libraries themselves (Room keeps RoomDatabase subclasses, Glance keeps
# ActionCallback implementations and its protobuf field names, Compose ships its
# own). The rules below cover the cases those do not, plus a few belt-and-braces
# keeps on classes R8 can only reach reflectively.

# ---------------------------------------------------------------------------
# Room
# ---------------------------------------------------------------------------

# room-runtime's consumer rule keeps `* extends RoomDatabase { void <init>(); }`,
# which covers AppDatabase but not the generated AppDatabase_Impl that
# Room.databaseBuilder loads by name (<database>_Impl) at runtime.
-keep class com.countdown.widget.data.AppDatabase_Impl { *; }

# The @TypeConverters class is instantiated by the generated DAO. Keeping the
# no-arg constructor is what that requires; the methods are called directly and
# would survive anyway, but a converter dropped by mistake fails at first query
# rather than at build time, so it is not worth the risk.
-keep class com.countdown.widget.data.Converters { <init>(); }

# The entity's field names are what the generated DAO maps columns onto, and are
# also what MigrationTestHelper/schema validation compares against. Room's
# identity hash check throws IllegalStateException on a mismatch, so keep the
# entity intact rather than let member renaming near it.
-keep class com.countdown.widget.data.CountdownItem { *; }

# Migration subclasses are anonymous objects held in Migrations.ALL and invoked
# through the Migration interface during an upgrade.
-keep class * extends androidx.room.migration.Migration { *; }

-dontwarn androidx.room.paging.**

# ---------------------------------------------------------------------------
# Glance / App Widget
# ---------------------------------------------------------------------------

# The four receivers are named in AndroidManifest.xml, so AGP's generated keep
# rules already retain them. This makes that explicit: a receiver R8 renames is
# a widget the launcher can no longer instantiate, and the failure only shows up
# when a user places the widget.
-keep class com.countdown.widget.widget.*CountdownWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver {
    public <init>();
    public *** getGlanceAppWidget();
}

# ActionCallback implementations are looked up by class name from the
# RemoteViews action the launcher sends back. glance-appwidget's consumer rule
# covers public ones; repeated here so it does not silently depend on that.
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

# Glance state is DataStore Preferences, whose serializer is protobuf-lite and
# reads field names reflectively.
-keepclassmembers class * extends androidx.glance.appwidget.protobuf.GeneratedMessageLite {
    <fields>;
}
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-keep class androidx.glance.appwidget.protobuf.** { *; }
-keep class androidx.datastore.preferences.protobuf.** { *; }

# Glance renders through a session/translation layer that resolves layout ids
# out of its own generated resource tables.
-keep class androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class androidx.glance.appwidget.GlanceAppWidget { *; }

# ---------------------------------------------------------------------------
# Kotlin / coroutines
# ---------------------------------------------------------------------------

# Coroutines' internal service loading and debug agent.
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# Enum entries are read by name in a few places (CardTheme.fromId, WidgetVariant
# persistence); proguard-android-optimize.txt keeps values()/valueOf() already,
# this keeps the constants themselves from being merged away.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
