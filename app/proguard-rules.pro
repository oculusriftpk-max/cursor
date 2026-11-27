# Keep JavaMail
-keep class javax.mail.** { *; }
-keep class javax.activation.** { *; }
-keep class com.sun.mail.** { *; }
-dontwarn java.awt.**
-dontwarn javax.security.**
-dontwarn javax.mail.**
-dontwarn javax.activation.**
-dontwarn com.sun.mail.**

# Keep services and receivers
-keep class * extends android.app.Service
-keep class * extends android.content.BroadcastReceiver
-keep class * extends android.service.notification.NotificationListenerService
-keep class * extends android.app.admin.DeviceAdminReceiver
-keep class * extends android.app.Application
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.ListenableWorker

# Keep activities
-keep class * extends android.app.Activity
-keep class * extends androidx.appcompat.app.AppCompatActivity

# Keep FileProvider
-keep class androidx.core.content.FileProvider { *; }
