# NiSA Launcher

适配 **HSAE NTDA3 平台车机**(Android 4.4.3,API 19,armeabi-v7a,1920×1080)的
社区版车机桌面(Home/Launcher),纯手写 View,**无 Gradle / 无 AndroidX / 无第三方依赖**
(API 19 + Dalvik 装不上)。一颗 `HomeActivity` 同时带 `HOME` 与 `LAUNCHER` 分类。

- 包名 `io.github.ybshayu.ns` · 应用名 **NiSA桌面**
- 设计空间 **1280×720**,`ScalingRoot` 等比缩放到实屏(1920×1080 恰好 1.5×)
- 一键构建:`build.cmd`(详见下文)

## 功能

| 功能 | 说明 |
|---|---|
| **导航卡** | 解析高德车机版标准协议广播(10001 引导 / 13012 车道 / 13011 路况与电子眼 / 60073 红绿灯),导航卡 + 导航 Hub 两处消费 |
| **车道引导** | 按广播的车道编号显示车道条,推荐车道高亮;内置 84 种车道状态图与环岛出口图 |
| **音乐(三音源)** | 蓝牙 A2DP + USB 音乐 + FM 收音,歌名/歌手/进度/上一下一曲,三槽并存按音源仲裁 |
| **天气** | 高德官网免 key 接口:GPS/IP 定位 → 逆地理 → 实时天气 + 温度区间 + 风力,30 分钟自动刷新 |
| **壁纸** | 昼夜双槽 + 内置文件选择器(相册/相机/下载/U 盘)+ 导入本地化 + 缩略图缓存 |
| **应用页** | PackageManager 动态查询 + 安装/卸载/更新广播同步 + 长按卸载 + 搜索过滤 |
| **三主页** | 卡片式 / 信息页 / 极简模式(三栏全高卡片,点击展开、长按换槽),左右滑动切换 |
| **设置** | 颜色自定义(10 槽位×27 色板)+ 天气城市 + 系统自检(车机服务/高德/网络状态)|
| **昼夜切换** | 车灯信号(ILL)优先 → 设置轮询 → 时间兜底,顶栏按钮手动循环 |
| **保活** | 前台服务防低内存车机 LMK 杀桌面;后台时数据层照收、回前台全量刷新 |

## 构建

```cmd
build.cmd
```

- 需要 Android SDK(build-tools **30.0.3**、platforms/**android-19**)与 JDK(8+,JDK 17 可用)。
  路径通过参数传入或设 `ANDROID_SDK` / `JAVA_HOME` 环境变量:
  `tools\build_apk.ps1 -SDKPath <路径> -JDKPath <路径>`。
- 首次构建会自动生成 debug 签名密钥(存于 `launcher\keystore\`,**不提交 git**);
  有平台密钥(`platform.pk8 + platform.x509.pem`)时用 `-KeyDir <目录>` 签出平台权限包。
- 产物:`launcher\build\out\NisaLauncher_v<版本>.apk`(版本号取自 AndroidManifest,
  改代码后记得 versionCode/versionName +1 并在 CHANGELOG.md 记一条)。

## 目录

```
├── launcher/            工程本体(app/src/main/{java,res})
├── tools/               Gradle-free 构建链(aapt2 → javac → d8 → zipalign → apksigner)
│                        与演示数据注入器(tools/demo_broadcast.py,adb 发高德标准协议广播)
├── build.cmd / build.ps1 / release.ps1   一键构建与发布
├── CHANGELOG.md         更新记录
├── LICENSE              Apache-2.0
└── NOTICE               声明文件
```

## 互操作性说明

本项目通过目标车机平台公开的 binder 服务名(`com.hsae.auto.IBINDER_*`)与标准广播协议
实现互操作:自行实现 AIDL 协议对话,不依赖、不包含、不分发任何厂商 SDK(`autosdk.jar`)
或固件文件;与高德车机版的交互仅依赖其对外开放的标准协议广播。

## 免责声明

本项目仅供学习与个人研究使用,按"现状"提供,不含任何保修。请勿在驾驶中操作或调试;
因安装、使用本软件造成的任何车辆功能异常或损失由使用者自行承担。本项目为非官方社区
作品,与东风日产、HSAE、高德等公司无任何隶属或合作关系;NISSAN、QASHQAI、逍客及相关
商标归其权利人所有,项目中出现仅用于描述设备兼容性。

## 许可证

[Apache-2.0](LICENSE)
