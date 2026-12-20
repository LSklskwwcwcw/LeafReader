<div align="center">

# 一页外刊 · Leaf Reader

每天读一篇英文。遇见生词，点一下听发音，再听它在原句里怎么读。

**[下载 Android 安装包](https://github.com/LSklskwwcwcw/LeafReader/releases/download/v0.5.0/LeafReader-0.5.0.apk)**　·　[版本记录与校验文件](https://github.com/LSklskwwcwcw/LeafReader/releases)　·　[反馈问题](https://github.com/LSklskwwcwcw/LeafReader/issues)

Android 9+　 ·　 面向 Android 16　 ·　 59.68 MB　 ·　 无需账号或 API 密钥

</div>

## 读一篇文章

| 逐行对照 | 点词与整句朗读 |
| :---: | :---: |
| <img src="docs/reading.png" alt="英中对照阅读界面" width="270"> | <img src="docs/word.png" alt="本地词典和单词、整句播放按钮" width="270"> |

截图来自 Appetize 的 Pixel 9 Pro 云端模拟器，系统为 Android 16。尚未在小米真机上验证音频输出。

1. 打开 **今日**。从 [The Conversation US](https://theconversation.com/us/articles.atom) 或 [MIT News](https://news.mit.edu/rss/feed) 获取文章。喜欢就点 **收藏**，点 **不感兴趣** 可换一篇。
2. 轻点标题或正文的英文单词。卡片里可以看词典释义、参考译文和所在句译文。点 **▶ 单词** 听发音，点 **▶ 整句** 听上下文。
3. 长按英文，拖动两端选择短语或长句，点系统菜单里的 **朗读** 或 **翻译**。菜单空间不足时展开更多选项。在卡片里可重播或停止，关闭卡片或退到后台会停止朗读。
4. 查不到新词时，可主动选择 **有道查词** 或 **搜索用法**。机器翻译和词形推断都有可能出错，特别是缩写、专名和新造词。

### 怎么选对照模式

| 模式 | 适合 | 选择范围 |
| --- | --- | --- |
| 逐行对照 | 边读边看，译文紧跟每一行 | 单行内选词，点词可听完整原句。断行可能改变译意 |
| 逐段对照 | 保留更多上下文 | 同一段内跨行拖选 |
| 仅看英文 | 先自行理解，再检查译文 | 正文可跨段拖选 |

## 小米手机与离线使用

**安装一次即可查词、英译中和听美式英语。** APK 内含词典、翻译模型与 Pico 合成器，朗读资源压缩后约 1.53 MB。无需另装语音包、Google Play 服务或 VPN。合成声音偏机械，生僻人名的读音仅供参考。

- 手机无法访问 GitHub 时，可从电脑下载 APK，核对校验值后用 USB 传到手机安装。只从可信来源安装。
- 断网也能试用。打开 **查词**，输入 `river` 或 `A small river runs through our town.`，点 **查询**，再点播放。首次启动模型可能需要几秒。
- 请保持系统 WebView 可用并及时更新。翻译需要 WebAssembly SIMD 和 Worker，朗读需要 WebAssembly 和 Web Audio。无声时先检查媒体音量和蓝牙输出。
- 获取新文章需要网络，国内网络对外刊站点的可达性会变化。应用约每六小时申请一次后台检查，当天已有文章就跳过。系统省电策略可能延后任务，打开应用也会检查。
- **升级提醒**　包名为 `cn.leaf.reader`。早期调试版和此正式版签名不同，不能直接覆盖。请先自行保存重要文章链接。卸载或清除数据会删除本地收藏和缓存，当前没有自动迁移功能。

## 数据与权限

英文朗读和翻译在本机运行，不向云端模型上传选文。外刊获取使用网络，网络状态和开机广播权限用于安排更新。收藏与缓存保存在应用私有目录。点击外部查询会把所选词交给有道或必应，打开原文会访问来源网站。复制和分享仅在用户操作时执行。

## 从源码构建

使用 JDK 17 或 21、Android SDK Platform 36、Build Tools 35.0.0。仓库包含 Gradle 8.13 Wrapper 和离线资源。初次构建需联网下载构建工具和依赖。

```powershell
git clone https://github.com/LSklskwwcwcw/LeafReader.git
cd LeafReader
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

macOS / Linux 使用 `./gradlew`。产物在 `app/build/outputs/apk/`。自行构建的 Release 需用自己的密钥签名。发布密钥不随项目分发。

- [阅读界面与选区](app/src/main/java/cn/leaf/reader/Reader.java) · [每日更新](app/src/main/java/cn/leaf/reader/Daily.java)
- [本地词典和 WebView 桥接](app/src/offline/java/cn/leaf/reader/) · [离线资源](app/src/offline/assets/mt/)
- 使用 Node.js 24 运行 `node tests/voice.mjs`，检查单词、句子和重复合成的 PCM 音频。此测试不检查手机扬声器。

## 组件与内容来源

[完整组件说明及模型来源](app/src/offline/assets/NOTICE.txt) 也可在应用内通过 **查词 → 开源组件与许可** 查看。

| 组件 | 用途 | 声明 |
| --- | --- | --- |
| [ECDICT](https://github.com/skywind3000/ECDICT) | 本地英汉释义及词形 | [MIT](app/src/offline/assets/ECDICT-LICENSE.txt) |
| [Firefox Translations](https://github.com/mozilla/translations) 与 [Bergamot](https://github.com/browsermt/bergamot-translator) | 英译简体中文 | [MPL 2.0](app/src/offline/assets/MPL.txt) |
| [SVOX Pico WASM](https://github.com/echogarden-project/svoxpico-wasm) 与 [美式英语二进制数据](https://android.googlesource.com/platform/external/svox/+/master/pico/lang/) | 本机合成英文语音 | [引擎 Apache 2.0](app/src/offline/assets/PICO-LICENSE.txt) · [语言数据说明](https://metadata.ftp-master.debian.org/changelogs/non-free/s/svox/svox_1.0%2Bgit20130326-14.1_copyright) |

外刊文章归各自作者及出版方所有。项目不附带新闻文章库，与来源站点无隶属关系。

