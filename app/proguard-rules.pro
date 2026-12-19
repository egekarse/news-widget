# ONNX Runtime uses JNI with class and method lookup.
-keep class ai.onnxruntime.** { *; }
# WorkManager and pinned Glance widgets persist class names across app upgrades.
-keepnames class * extends androidx.work.ListenableWorker
-keepnames class * extends androidx.glance.appwidget.GlanceAppWidget
