# QuickJS JNI bridge: quickjs_jni.c resolves the class and these members BY NAME
# (FindClass / GetStaticMethodID / the exception ctor) — renaming any of them breaks
# every engine callback at runtime.
-keep class io.ymusic.quickjs.QuickJsNative { *; }
-keep class io.ymusic.quickjs.QuickJsException { <init>(java.lang.String); }

# mse_host_jni.c FindClass / INSTANCE / fire — C OnEnded hops here.
-keep class io.ymusic.mse.MseJsEventBridge { *; }
-keep class io.ymusic.mse.MseLogBridge { *; }

# WebView page JS calls bridge methods through addJavascriptInterface.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# kotlinx.serialization: plugin-generated serializers are looked up via the Companion.
# The library ships consumer rules, but the named-companion lookup needs the app side too.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$Companion Companion;
}
-keep,allowshrinking,allowobfuscation class <2>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# Crash logs must map back to source lines; the file name is renamed, not dropped.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The app log and the feedback export group failures by exception type, and the telemetry matches
# TrailMark by name: unrenamed, and pinned against R8 class merging folding unrelated exceptions
# into one type. Unused throwables are still removed.
-keepnames class * extends java.lang.Throwable

# Media3's FFmpeg extension (vendored in :player): libffmpegJNI calls back into the decoder by name.
-keep,includedescriptorclasses class androidx.media3.decoder.ffmpeg.FfmpegAudioDecoder {
    private java.nio.ByteBuffer growOutputBuffer(androidx.media3.decoder.SimpleDecoderOutputBuffer, int);
}

# FreezeWatchdog reads and heals Compose's frame dispatch by field name (heal() re-posts
# dispatchCallback); renamed fields would turn the recovery into a logged no-op.
-keepclassmembers class androidx.compose.ui.platform.AndroidUiDispatcher {
    *** dispatchCallback;
    *** scheduledTrampolineDispatch;
    *** scheduledFrameDispatch;
    *** toRunTrampolined;
    *** toRunOnFrame;
}
-keepclassmembers class androidx.compose.runtime.BroadcastFrameClock {
    public boolean getHasAwaiters();
}
-keepclassmembers class androidx.compose.runtime.PausableMonotonicFrameClock {
    public boolean isPaused();
    *** latch;
}
