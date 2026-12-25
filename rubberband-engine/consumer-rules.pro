# PengramVoiceChanger грузит движок рефлексией по литеральному имени класса,
# а интерфейс вызывается через PengramVoiceEngine: R8 не должен их переименовывать.
-keep class org.telegram.rubberband.RubberBandEngine { *; }
-keep interface org.telegram.messenger.PengramVoiceEngine { *; }
