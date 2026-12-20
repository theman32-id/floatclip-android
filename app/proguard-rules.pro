# FloatClip release rules.
# Room generates its implementation classes at compile time; keep the database
# entry points so a future minified release does not strip them.
-keep class com.floatclip.app.data.** { *; }
-keep class androidx.room.** { *; }
-dontwarn androidx.room.paging.**
