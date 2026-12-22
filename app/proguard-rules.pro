# ProGuard / R8 Keep Rules for Score Archery App

# Keep Room database entities and DAOs
-keep class com.example.score.data.** { *; }
-keepclassmembers class com.example.score.data.** { *; }

# Keep ViewModel classes
-keep class com.example.score.ui.scoring.ScoringViewModel { *; }
