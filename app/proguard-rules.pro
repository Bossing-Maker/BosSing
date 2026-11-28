# ProGuard / R8 rules for MidiKaraokePlayer (:app)

# Keep RustBridge and all JNI / native methods and companion/object helpers intact
-keep class com.example.midikaraokeplayer.RustBridge {
    *;
}
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Keep Un4seen BASS and BASSMIDI classes, callbacks, and struct fields accessed via JNI
-keep class com.un4seen.bass.** {
    *;
}
