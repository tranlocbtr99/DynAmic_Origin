# Keep reflection targets for vivo SuperX / OriginIsland hidden APIs.
# These are resolved by name at runtime (NotificationManager.setSuperXInfosSceneList, etc.)
-keep class com.originisle.android.** { *; }
-keep class com.aikeybridge.** { *; }
-keep class rikka.shizuku.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
-keep class org.conscrypt.** { *; }

-keepclassmembers class android.app.NotificationManager {
    *** setSuperXInfosSceneList(...);
    *** getSceneStatus(...);
    *** isSupportCustomFun(...);
    *** canPostPromotedNotifications(...);
}
-keepclassmembers class android.app.SearchManager {
    *** launchAssist(...);
}
-dontwarn org.conscrypt.**
-dontwarn rikka.shizuku.**
-dontwarn org.lsposed.hiddenapibypass.**
-dontwarn com.android.internal.**
