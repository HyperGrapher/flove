# Spotify's kit fills these classes by reflection from what the Spotify app sends (gson), so their names and fields stay.
-keep class com.spotify.protocol.types.** { *; }
-keepattributes Signature, *Annotation*
# Named in annotations or for an optional second JSON library; neither is in the app.
-dontwarn com.fasterxml.jackson.**
-dontwarn com.spotify.base.annotations.**
