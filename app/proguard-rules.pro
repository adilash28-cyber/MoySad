# Keep Firebase / model classes for Firestore serialization
-keep class com.adilfarm.app.domain.model.** { *; }

# Keep BroadcastReceivers used by AlarmManager and BOOT_COMPLETED
-keep class com.adilfarm.app.notifications.TaskReminderReceiver { *; }
-keep class com.adilfarm.app.notifications.TaskReminderBootReceiver { *; }

# Prevent R8 warnings on optional Firebase / Play Services annotations
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
