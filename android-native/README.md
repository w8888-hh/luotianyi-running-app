# android-native · v2.1 原生版

洛天依陪跑的**纯原生**安卓实现，跟根目录的网页版、`android/` 里的 Capacitor 壳是三条不同的技术路线。

v2.1 不用 WebView、不用 Capacitor、不依赖任何第三方 UI 库：一个 `Activity` 加一堆自绘 `View`，Java 画布直接画。

## 为什么重写

v1.4 是「网页塞进 WebView」。真机上两个绕不过去的问题：

1. 玻璃花的透明度合成在 WebView 里会掉色，花看起来像一层灰玻璃，看不清。
2. 首页那朵花是静态大图，放大到 860px 就糊——网页版靠 CSS 缩小蒙混，原生的绘制尺寸是实打实的。

v2.1 的做法：花改成 70 帧逐帧序列（绽放 50 帧 + 呼吸循环 20 帧），素材从 640 重渲到 1024，`FlowerView` 用 LRU 只留 8 帧在内存里，边播边解。锐度指标（FIND_EDGES 方差）从 462.8 涨到 569.2。

## 目录

```
android-native/
├── app/src/main/java/com/cory/ltyrun/nativeapp/
│   ├── MainActivity.java     # 单 Activity，管理 5 个页面切换与权限
│   ├── FlowerView.java       # 花：LRU 帧缓存、惰性解码、辉光/落影
│   ├── GardenView.java       # 赏花页：12 个月时间轴、连续拖动
│   ├── HomeView.java         # 首页：花 + 跑法卡 + 主题切换
│   ├── SportView.java        # 运动页：计时环、节拍器、步频、音量
│   ├── MusicView.java        # 音乐页：曲库、导入、播放模式
│   ├── SettingsView.java     # 设置页（版本号连点 7 次开调试面板）
│   ├── Hr.java / HrSheet.java # 蓝牙心率：扫描、连接、断线重连
│   ├── Geo.java              # 定位与配速
│   ├── Player.java           # 播放器
│   ├── Metronome.java        # 节拍器（木块/电子两种音色，现场合成）
│   ├── Voice.java / VoicePool.java / VoicePlan.java  # 语音播报
│   ├── Store.java            # 偏好存储
│   └── ...
├── app/src/main/res/         # 图标、主题
└── app/src/main/assets/
    ├── frames/               # 280 张 1024×1024 WebP（4 朵 × 70 帧）
    └── bg/                   # 8 张默认背景
```

## 构建

前置：**JDK 17**、Android SDK（compileSdk 34）。Gradle 用仓库自带的 wrapper（8.7），不用另装。

```bash
cd android-native
./gradlew assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

Windows 上如果 `gradlew` 没执行权限，用 `gradlew.bat assembleRelease`。

`app/build.gradle` 里 `signingConfig signingConfigs.debug`——**仓库里这份是 debug 签名**，自己发布要换成自己的 keystore，否则装过正式版的机器覆盖安装会失败。

版本号：`versionName "2.1.0-native"`、`versionCode 2`。

## 素材

| 目录 | 仓库里有吗 | 说明 |
|---|---|---|
| `assets/frames/` | ✅ 有（40 MB） | 自己用 Blender 渲的玻璃花，280 张。缺了就没花可看，所以必须带 |
| `assets/bg/` | ✅ 有（1.1 MB） | 8 张默认背景 |
| `assets/voices/` | ❌ 没有 | 59 句语音在**仓库根目录 `voices/`**（网页版共用同一批）。要用就复制过来：`cp ../voices/*.wav app/src/main/assets/voices/` |
| `assets/music/` | ❌ 没有 | 内置曲目是有版权的商业歌曲，不进仓库。App 里「本地导入」照常可用，只是没有预置歌单 |

语音缺失不会崩：`Voice.java` 里 `openFd()` 抛异常会被吞掉，那一句播报直接跳过。

## 已知限制

- **蓝牙心率没在真心率带上实测**。代码是按 Nordic 官方样例的策略写的（扫描 4.5 秒取 RSSI 最强、`TRANSPORT_LE`、20 秒连接超时、status 133 / 意外断开退避重试最多 3 次、重试前 `gatt.close()`、同时覆盖 API 33 前后两个 `onCharacteristicChanged` 签名），但模拟器没有 BLE 外设，只能在逻辑层验证。真机连不上请带上机型 + 手环型号提 issue。
- 只在 1080×2340 / 440dpi 上做过适配和截图验证，其他分辨率没逐台看过。
- 应用内没有崩溃上报，出问题只能靠 logcat。
