# jniLibs

Сюда `scripts/build-native.ps1` кладёт `libZeroTierOneJNI.so` по ABI:

```
jniLibs/
├── arm64-v8a/libZeroTierOneJNI.so
├── armeabi-v7a/libZeroTierOneJNI.so
├── x86/libZeroTierOneJNI.so
└── x86_64/libZeroTierOneJNI.so
```

Бинарники не коммитятся: они собираются из исходников ZeroTierOne (MPL-2.0)
локально или в CI. Без них приложение запускается, но показывает «Ядро не
собрано» и не может поднять туннель.
