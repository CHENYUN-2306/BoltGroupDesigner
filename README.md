# 螺栓组设计助手（BoltGroupDesigner）

V1.3.0 · Android 8.0+ · 离线计算

七步向导支持六种平面布置、Fx/Fy/Fz/Mx/My/Mz、三维作用点及名义拉剪应力。普通承压型与轴向受拉选项使用同一理想化刚性板、等刚度、双向线性模型。预紧摩擦型提供单一有效摩擦面的纯平移抗滑移校核。

## 坐标与判据

XY 为螺栓组所在平面，+Z 为拉向。使用右手坐标系，按 `Mc = M + e × F` 换算形心力矩。原 V1.0.0 的参考点保留全局坐标含义，新增 Z 默认为 0。mm/m 同步转换布置、边距和作用点，计算以 mm、N、N·mm、MPa 为内部单位。

轴向矩阵 `[Iy Ixy; Ixy Ix]` 通过对称特征分解求解。小特征值不超过大特征值的 10⁻¹² 时采用秩亏求解；秩亏时单独检验力矩方向是否可实现。平衡校验分别使用 10⁻⁸ N、10⁻⁶ N·mm 的绝对容限，并加上目标分量绝对值的 10⁻⁹。超出容限或目标方向超出几何支承空间时，停止应力校核。

负轴向结果保留为压向支承反力需求。存在压向需求时停用组合指标。截面不同或未经确认时，组合应力只作参考。各项许用值由用户输入，名义应力比较不构成整套连接或标准符合性判定。V1.3.0 新增预紧、串联刚度及理想同轴单螺栓接触分离模型。复杂组接触和撬力仍未开放。

## 构建与测试

使用 JDK 17 和 Android SDK 35。在项目根目录执行：

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
```

安装包位于 `app/build/outputs/apk/debug/app-debug.apk`。连接设备或启动模拟器后可执行 `./gradlew :app:connectedDebugAndroidTest`。

## 页面与本地数据

首页预览、五步设计、结果五页签（综合概览、失效模式、受力图形、螺栓明细、计算过程）、资料四入口和我的。我的页面可以保存、重命名、删除项目并设置新项目默认单位与显示精度。草稿和历史本机保存，旧计算记录打开后重新计算。

## 产物与版本记录

GitHub Actions 的 Android V1.3.0 工作流上传调试 APK 和 JUnit/Lint 报告。详见 [更新记录](CHANGELOG.md)、[计算说明](CALCULATION.md) 与 [测试报告](TEST_REPORT.md)。接触、疲劳、孔壁承压、螺纹脱扣和塑性等实际连接失效模式不在当前模型范围内。

V1.3.0 加入装配剖面与预紧交互曲线。详见 [标准目录](STANDARD_DATABASE.md)、[材料目录](MATERIAL_DATABASE.md) 与 [模型限制](MODEL_LIMITATIONS.md)。
