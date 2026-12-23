# Keep data models and custom GTFS-RT decoder intact if minification is enabled later.
-keepattributes *Annotation*
-keepclassmembers class my.transit.kltracker.data.model.** { *; }
