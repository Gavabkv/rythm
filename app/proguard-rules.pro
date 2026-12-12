# R8 в release: сжимаем код и ресурсы, но не обфусцируем собственные классы —
# имена enum и data-классов используются в сохранённых настройках/бэкапах (valueOf по строке).
-keep class com.example.pulse.** { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepattributes Signature, InnerClasses, EnclosingMethod
