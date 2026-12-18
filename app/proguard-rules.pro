# Add project specific ProGuard rules here.
# Compose and AndroidX ship their own consumer rules.
-keepattributes *Annotation*

# sherpa-onnx calls into these classes from JNI, so names and members must survive R8.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**