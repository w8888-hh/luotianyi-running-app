# 洛天依陪跑 · RUN

> 洛天依语音陪跑应用 —— 节拍器 + 心率监测 + 音乐播放 + 语音引导，让跑步不再孤单

**当前版本：v2.1 原生版**（2026-11-28，纯原生重写，源码见 [android-native/](android-native/)） · 上一版 **v1.4** · [更新日志](CHANGELOG.md) · [给观众的介绍](B站介绍-v1.2.md)

![洛天依陪跑](luotianyi-running-app-icon.png)

## 真机截图（v1.4 · Magic7 Pro 实拍）

| 首页 | 赏花 · 花历 |
|------|------------|
| ![首页](screenshots/v14_01_home.jpg) | ![赏花](screenshots/v14_02_flower.jpg) |

| 跑步 · 主控 | 跑步 · 调节 |
|------|------------|
| ![跑步主控](screenshots/v14_03_run_p1.jpg) | ![跑步调节](screenshots/v14_04_run_p2.jpg) |

| 设置 | 软件信息与引用致谢 |
|------|------------|
| ![设置](screenshots/v14_05_settings_top.jpg) | ![软件信息](screenshots/v14_06_about.jpg) |

## 三种跑法

| 跑法 | 谁定节奏 | 说明 |
|------|----------|------|
| **跟天依跑** | App | 节拍由慢到快带你跑，跑满歌单总时长自动结束。四个阶段各占多少可以自己调 |
| **天依跟你跑** | 你的心率 | 按心率自动切换四个区间，节拍器渐进把你带到该区间的标准步频，歌单随心率排序 |
| **自定义 BPM** | 你 | 自己定一个固定步频（60–220），节拍器全程不变速、不分阶段、不自动结束，跑步中可随时调整 |

## 功能特性

### 训练

- **自定义 BPM 模式**：自己定步频，跑步页顶部的胶囊点一下就能改，改完当拍生效
- **四阶段占比可调**（跟天依跑）：总时长仍等于歌单总长，四个阶段各占多少由你定，改一根滑块其余自动重分
- **节拍器渐进引导**（天依跟你跑）：每秒最多变 2.5 拍，不再一步跳十几拍；页面会显示 `BPM 165 → 172`，让你知道天依正把你往哪个节奏带
- **节拍器音色可选**：木块（默认，噪声瞬态 + 共鸣体合成，像打击乐）/ 电子（原方波，刺耳但户外穿透力强）
- **阶段时间提示**：当前第几阶段、本阶段剩余、距下一阶段还有多久、全程剩余
- **开跑即出声**：节拍器一响，音乐立刻跟上
- **结束总结**：时长、距离、平均配速、平均心率，外加一张心率变化曲线

### 音乐

- **本地导入**：mp3 / flac / wav 等，2MB 分块 + 预读流水线 + 并发 2，整批比原来快 58%–78%（40MB 单文件 3.7s → 1.6s）
- **导入持久化**：重启 App 不用重新导入
- **移除与恢复**：不需要的歌可以移除（只出歌单，不删本地文件），之后还能加回来
- **批量导入**：内置专辑里长按进入多选，一次加整张专辑
- **三种播放模式**：顺序 / 随机 / 智能（按心率排序）
- **BPM 曲库**：内置 25057 首曲目的 BPM 库，命中就不用检测；未命中才解码分析，测过的会记住，重启不用重算
- **运动歌单**：跑完可以把这次听过的歌按日期存成歌单，详情页能看曲目、歌手、时长

### 安卓专属

- **常驻通知条**：锁屏和通知栏都能看到时长、距离、配速、心率、BPM、阶段、当前曲目
- **通知栏控制**：上一首、播放暂停、下一首、暂停·开始运动、结束运动。图标随状态切换，跟实际播放状态实时同步
- **原生蓝牙心率**：通过 `@capacitor-community/bluetooth-le` 连接手环 / 心率带

### 语音与界面

- **59 句洛天依语音**：阶段提示 + 控制语音 + 随机鼓励语，本地音频优先，缺失才回退系统 TTS
- **字幕显示**：语音播报时同步显示文字
- **暗色主题**：深夜跑步不刺眼
- **心率环 / 心率条**：高性能与低性能两套渲染，按设备自动降级

## 快速开始

### 用安卓 App（推荐）

到 [Releases](../../releases) 下载 APK，安卓 8.0 以上直接装。

当前版本：**v2.1 原生版**（原生重写，约 94 MB）· 上一版 **v1.4**（约 75 MB）

v2.1.0 的安装包：[`luotianyi-running-v2.1-native.apk`](../../releases/download/v2.1.0/luotianyi-running-v2.1-native.apk)（包名 `com.cory.ltyrun.nativeapp`，可与 v1.4 共存安装）

v2.1 是把界面整套重写成安卓原生的版本（不用 WebView）：同样的玻璃质感四季花，改成逐帧序列 + 惰性解码，素材从 640 重渲到 1024，锐度指标 +23%，常驻内存稳在 40 MB 上下；赏花页的时间轴支持全程连续拖动；蓝牙心率带重做了扫描选信号最强、连接超时、断线退避重连。源码在 [android-native/](android-native/)。

```
https://github.com/w8888-hh/luotianyi-running-app/releases
```

> 两个版本并存：`v1.4` 是 Capacitor 壳（网页版塞进 WebView），`v2.1` 是纯原生自绘。
> 手机上有旧版的话直接覆盖安装即可，数据不会丢。

> **2026-11-05 已替换同一个链接下的 APK**（`versionCode 9`，版本仍是 v1.4）。
> 这次只改蓝牙心率这一块：设备列表改用广播里的真实名称（安卓 9 上 `getName()` 拿不到没配对设备的名字，
> 之前列表里大半个 MAC 地址就是这么来的）、默认不做过滤直接列出附近全部设备、连接时序对齐 v1.3
> （连上后等 900ms 再发现服务、再等 300ms 订阅心率、写 CCCD 失败重试 3 次）、直连失败自动转系统后台连接。
> 手机上有旧版的话直接覆盖安装即可，数据不会丢。

第一次开跑会要通知权限 —— 给了才有常驻通知条；不给也不影响跑步，只是没有通知条。

心率功能需要连蓝牙手环或心率带。不连也能跑，只是「天依跟你跑」会退回按时间推进。

### 在浏览器里跑（功能受限）

```bash
python -m http.server 8000
# 或 npx serve .
```

然后打开 `http://localhost:8000`。

浏览器版没有原生通知条，蓝牙走 Web Bluetooth（仅 Chrome / Edge，且必须 HTTPS 或 localhost）。

### 自己编译 APK

**v2.1 原生版（推荐）** —— 纯 Java + Canvas，不需要 Node：

```bash
cd android-native
./gradlew assembleRelease        # Windows: gradlew.bat assembleRelease
# 产物 app/build/outputs/apk/release/app-release.apk
```

前置只要 JDK 17 + Android SDK（compileSdk 34）并设好 `ANDROID_HOME`。素材说明（哪些进了仓库、哪些要自己补）见 [android-native/README.md](android-native/README.md)。

**v1.4 Capacitor 版** —— 网页版塞进 WebView，需要 Node：

```bash
npx cap sync android
cd android && ./gradlew assembleDebug
```

完整的原生工程搭建步骤（Capacitor 初始化、插件注册、权限配置）见 [android/README.md](android/README.md)。版本号在 `android/app/build.gradle` 的 `versionName`。

## 项目结构

```
running_app/
├── integrated.html          # 单文件应用（UI + 逻辑，最终部署的就是它）
├── core/
│   ├── engine.js            # 核心引擎（纯逻辑，不依赖 DOM）
│   └── bpm-detective.js     # BPM 检测（开源库）
├── assets/
│   ├── bpm_library.json     # 内置 BPM 曲库（25057 首）
│   └── music_meta.json      # 内置音乐的 BPM / 时长
├── voices/                  # 洛天依语音（16 句 wav）
├── android/                 # 自己写的安卓原生代码（通知条插件等）
├── android-native/          # v2.1 原生版整套源码（纯 Java Canvas，无 WebView）
├── legacy/                  # 早期的拆分版（index.html + app.js + style.css），仅留档
├── docs/                    # 引擎 API 文档、语音脚本清单
├── _validate.js             # 语法 + 关键成员存在性校验
├── _smoke.js                # 运行时冒烟测试（Node 里真跑引擎）
├── _bench_import.js         # 导入性能基准
├── API.md                   # 引擎 API 文档
├── voice_script.md          # 语音脚本清单
├── CHANGELOG.md             # 更新日志
├── B站介绍-v1.2.md          # 面向观众的版本介绍
└── README.md
```

## 技术架构

### 核心引擎 `core/engine.js`

纯逻辑层，不依赖 DOM，可在 Node 里直接 `require` 做测试。提供：

- **Metronome**：Web Audio 前瞻调度（lookahead 25ms / 提前 0.12s 调度），支持 BPM 实时渐变
- **MusicPlayer**：播放列表、三种模式、BPM 曲库匹配与检测、存档
- **VoiceEngine**：本地音频优先 + 系统 TTS 回退，串行队列避免重叠
- **HeartRateMonitor**：Web Bluetooth 心率采集
- **RunnerEngine**：三种跑法的状态机，事件驱动

### 节拍器音色

不再是单个方波。木块音色由三层合成：

1. 白噪声过带通 → 敲击瞬态（24–38ms）
2. 三角波，起音频率为基频的 1.5 倍并在 12ms 内滑到基频 → 共鸣体（58–90ms）
3. 低通（3.8–5.2kHz）削掉刺耳高频

### 事件驱动

```
UI  ← 订阅事件 ——  核心引擎  ← 调用 API ——  UI
        (state / stage / bpm / beat / voice / heartrate / tick / runmode)
```

### 测试

```bash
node _validate.js   # 语法 + 关键成员存在性 + 回归断言
node _smoke.js      # Node 里真跑引擎：三种跑法、播放模式、导入、存档
node _bench_import.js
```

`_smoke.js` 会真的 `require` 引擎、用真的 `MusicPlayer`（只覆盖必要的部分）跑起来 —— 纯字符串检查抓不到运行时错误，比如曾经漏掉的 `const row = document.createElement('div')`。

## 开源声明

本项目 **100% 开源**，采用 [MIT License](LICENSE)，你可以自由地商用、修改、分发、私有使用。唯一要求是保留版权声明和许可证文本。

### 不在仓库里的内容

| 类别 | 说明 |
|------|------|
| 个人跑步记录 | 运动数据、心率历史、跑步轨迹 |
| 个人账号信息 | 头像、昵称、邮箱、手机号 |
| 个人音乐库 | 用户自行导入的本地音乐 |
| APK 安装包 | 体积太大，通过 Releases 分发（`.gitignore` 已排除） |
| Capacitor 生成的图标 / 闪屏 | 可由 `npx cap add android` 重新生成 |

## 引用与致谢

**作者**：Cory（B站：@本人内心十分开朗）

| 内容 | 来源 / 版权 |
|------|-------------|
| 洛天依语音（59 条，GPT-SoVITS 合成） | 模型：[@只想干饭的麦克斯韦妖](https://github.com/xdedmmc2/GPT-SoVITS-Luo-Tianyi) · 声音形象版权：**上海禾念信息科技有限公司** |
| 洛天依官方立绘 4 张（内置背景：荷塘月色 / 伞下 / 星夜 / 上海日落） | 洛天依官方物料，版权归上海禾念及相关画师所有 |
| bpm-detective.js（BPM 检测） | 开源库，作者见其仓库 |
| BPM 曲库（25057 首，`assets/bpm_library.json`） | 由作者整理，仅作离线匹配参考 |

**特别说明**

- 本项目是**粉丝作品（同人应用）**，与上海禾念 / Vsinger 无隶属、合作或授权关系
- 洛天依相关素材仅随本项目作**非商业学习交流**分发；权利人如要求移除，将立即处理
- `voices/` 是示例语音，可按 [voice_script.md](voice_script.md) 命名规范替换为自有音色

## 隐私保护

- **本地优先**：所有功能在本机运行，不需要注册账号
- **数据不上传**：没有服务器，跑步记录只存在你的设备上
- **无追踪**：无埋点、无统计、无广告、无第三方 SDK
- **开源可审计**：代码完全公开，隐私相关实现可以直接翻代码核对

## 注意事项

- **安卓 13+**：通知是运行时权限，拒绝后不会有常驻通知条（但不影响跑步）
- **蓝牙心率**：推荐用标准心率带（Polar / 佳明 / 迈金 / Coospo 等，广播里带标准心率服务）。小米手环实测配对后不再广播，基本连不上；华为 / 荣耀手环需先在官方 App 里打开「心率广播」。完整实测过程与边界见 [心率连接-实测记录.md](心率连接-实测记录.md)
- **iOS**：Safari 不支持相关能力，本项目只面向安卓
- **音频自动播放**：首次播放需要用户交互（点「开始跑步」即满足）

## 语音替换

仓库里的 `voices/` 是示例语音。想换成自己合成的音色，按 [voice_script.md](voice_script.md) 的命名规范放同名文件进去即可，支持 mp3 / wav / ogg / m4a。

常用生成方式：GPT-SoVITS（社区 LuoTianyi 模型）、ACE Studio、VOCALOID。

## 贡献

欢迎提交 Issue 和 Pull Request。改引擎相关逻辑的话，麻烦顺手补一条 `_smoke.js` 的断言 —— 这类纯逻辑改动光靠肉眼看很容易漏。

## 许可证

[MIT License](LICENSE) © 洛天依陪跑社区

---

天依陪你跑，每一步都不孤单 —— 开源、免费、无广告、保护隐私
