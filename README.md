# 螺栓组设计助手（BoltGroupDesigner）

V1.0.0 · Android 8.0+ · 完全离线

本应用用于普通承压型螺栓组的平面内弹性剪力分配，支持 Fx、Fy 和 Mz。计算所得为单剪切面的名义平均剪应力。孔壁承压、板件破坏、连接面摩擦、轴向荷载和倾覆力矩不在本版校核范围内。许用应力由使用者按项目依据输入。

## 构建与测试

使用 JDK 17 和 Android SDK 35。在项目根目录执行：

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
```

安装包位于 `app/build/outputs/apk/debug/app-debug.apk`。连接设备或启动模拟器后可执行 `./gradlew :app:connectedDebugAndroidTest`。
