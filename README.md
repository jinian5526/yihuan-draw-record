# 异环抽卡记录

一个离线运行的抽卡记录工具，用来统计《异环》三个卡池（限定 / 常驻 / 弧盘）的出货、平均抽数、保底进度与版本数据。提供单文件网页版和安卓 APK 两种形态，**所有数据只保存在设备本地，不联网、不上传**。

> 本项目为非官方个人兴趣项目，与《异环》游戏官方及任何关联公司无关。

## 下载

- **Windows 安装包**：[v1.1.4 Setup](https://github.com/jinian5526/yihuan-draw-record/releases/download/v1.1.4/yihuan-draw-record-setup-v1.1.4.exe)
- **Android APK**：[v1.1.4](https://github.com/jinian5526/yihuan-draw-record/releases/download/v1.1.4/yihuan-draw-record-v1.1.4.apk)
- **单文件网页版**：直接用浏览器打开 [`app/index.html`](app/index.html) 即可，无需安装

两个安装包均为公开版本，不含任何个人抽卡记录。

所有历史版本见 [Releases](https://github.com/jinian5526/yihuan-draw-record/releases)。

## 截图

<table>
<tr>
<td align="center"><b>抽卡总结</b><br><img src="docs/screenshots/01-summary.jpg" width="155"></td>
<td align="center"><b>卡片展示</b><br><img src="docs/screenshots/02-cards.jpg" width="155"></td>
<td align="center"><b>数据导入</b><br><img src="docs/screenshots/03-import.jpg" width="155"></td>
<td align="center"><b>设置</b><br><img src="docs/screenshots/04-settings.jpg" width="155"></td>
<td align="center"><b>应用图标</b><br><img src="docs/screenshots/05-icon.png" width="155"></td>
</tr>
</table>

## 功能

- **抽卡总结**：总抽数、平均出金、欧皇等级、近期评价、四列统计（限定池每 S 级 / 常驻池每 S 级 / 弧盘池每 up / 总 S 级数）
- **卡片展示**：按头像网格浏览每次出货，支持抽卡记录排序（默认时间由近到远，可切换反向）；支持自定义角色 / 弧盘头像（上传裁剪、自动铺金底）
- **版本统计**：内置版本表 + 可自行追加版本，自动按日期归档
- **数据导入 / 备份**：录入抽卡记录、自定义头像、新增版本；JSON 备份导出与导入；支持撤回与保存
- **个性化**：深浅色 / 跟随系统、8 套纯色背景、自定义背景图与开屏图（可裁剪）、主题色、透明度、渐变、实验性液态玻璃
- **安卓适配**：沉浸式状态栏、文件选择器、系统返回键、本地 WebView 承载

## 目录结构

```
app/index.html                 单文件网页版（可直接用浏览器打开）
android/                       Android 壳工程
  app/assets/index.html        与 app/index.html 保持一致，构建时打包进 APK
  app/java/.../MainActivity.java
  app/res/                     图标、样式、字符串
  build.sh                     构建脚本（需本机 JDK + Android SDK）
tools/                         头像素材处理脚本（不内置原始美术素材）
demo/liquid-glass.html         液态玻璃效果演示页
```

## 本地运行

直接用浏览器打开 `app/index.html` 即可，无需服务器、无需联网。

## 构建 APK

需要 JDK 17+ 与 Android SDK Platform 35 / Build Tools 35.0.0，并确保 `java`、`javac`、`python` 可用。

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
export KS_PASS=你的签名口令          # 正式分发务必设置；不设置会用示例口令生成测试密钥
cd android && bash build.sh
```

产物在 `android/build/异环抽卡记录.apk`。可选环境变量：`BUILD_TOOLS`、`ANDROID_JAR`、`AAPT2`、`D8`、`ZIPALIGN`、`APKSIGNER`、`KS`、`KEY_ALIAS`、`KEY_PASS`、`OUT`，用于适配不同版本的 SDK。

> **注意**：`android/keystore/` 和 `android/build/` 已被 `.gitignore` 排除。签名密钥和构建产物不要提交到仓库。

## 素材说明

内置头像由公开的角色立绘经脚本裁切、抠白底、加金色渐变底后内嵌为 data URL；`tools/` 只提供处理脚本，原始立绘素材不随仓库分发，版权归原权利人所有。图标由相同方式生成。

## 液态玻璃

设置 → 主题与外观 → 液态玻璃，默认为关闭。这是一个实验性的毛玻璃 + 折射亮边效果，仍在测试中；遇到显示异常请关闭该选项。实现原理见 `demo/liquid-glass.html`。

## 许可

[MIT](LICENSE) © 异环抽卡记录 开发者

免责声明：本软件仅供个人学习、数据分析与玩家交流使用，统计数据不代表游戏官方口径。请通过正规渠道游玩游戏。使用本软件导致的任何数据丢失或设备异常，开发者不承担责任。
