# Android can restore a serialized tab, course page, or drill written by an older release.
-keep class dev.counttr.** implements java.io.Serializable { *; }
# An empty list in a saved drill can use Kotlin's serializable singleton.
-keep class kotlin.collections.EmptyList { *; }
