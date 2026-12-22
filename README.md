# JMComicPlus

<p align="center">
  <img src="shared/icons/app.png" alt="JMComicPlus Logo" width="120">
</p>

基于 Material Design 3 设计语言，使用 Kotlin & Compose Multiplatform 构建的 JMComic 第三方客户端

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-a503fc?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=5d028f"/>
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose_Multiplatform-4285F4?style=for-the-badge&logo=jetbrains&logoColor=white&labelColor=1a4991"/>
  <img alt="Material You" src="https://custom-icon-badges.demolab.com/badge/Material_You-lightblue?style=for-the-badge&logoColor=333&logo=material-you&labelColor=367fa3"/>
  <a href="https://github.com/y1cwsqs/y-manwa/releases/latest">
    <img src="https://img.shields.io/github/v/release/y1cwsqs/y-manwa?include_prereleases&style=for-the-badge&logo=github&logoColor=white&color=a1168e&labelColor=700f63" alt="Release"/>
  </a>
  <a href="https://github.com/y1cwsqs/y-manwa/stargazers">
    <img src="https://img.shields.io/github/stars/y1cwsqs/y-manwa?style=for-the-badge&logo=github&logoColor=white&color=ffff00&labelColor=a1a116" alt="Stars"/>
  </a>
  <a href="https://github.com/y1cwsqs/y-manwa/issues">
    <img src="https://img.shields.io/github/issues/y1cwsqs/y-manwa?style=for-the-badge&logo=github&logoColor=white&color=ff3f6f&labelColor=870b2a" alt="Issues"/>
  </a>
  <a href="https://github.com/y1cwsqs/y-manwa/blob/main/LICENSE">
    <img src="https://img.shields.io/github/license/y1cwsqs/y-manwa?style=for-the-badge&color=4CAF50&labelColor=2E7D32" alt="License"/>
  </a>
</p>


## 简介

JMComicPlus 是一个基于 Compose Multiplatform 开发的 JMComic 第三方客户端，采用 Material Design 3 设计规范。

> 本项目为与 JMComic 官方无任何关联。

## 平台支持

- `Android`
- `Windows`
- `Ios`
- `Macos`
- `Linux`

## 下载

前往 [Releases](https://github.com/y1cwsqs/y-manwa/releases/latest) 下载 `android.arm64.apk`。Android 版默认检查更新，也可从「我的」或设置中手动检查。发现新版本后，可在 App 里下载，再由 Android 系统确认安装；也可用浏览器打开发布页。已经关闭自动检查的设备仍尊重原设置。

### 公开构建与旧版迁移

- 发行版按维护者授权包含原默认订阅，用户手动设置的订阅优先。包子漫画、MangaBall 和嬉皮原生目录均使用内置代理。公开构建下载固定版本的 Mihomo 官方 ARM64 内核，核验校验值并附许可证与对应源码。开发者在干净工作树构建前先执行 `python3 tools/fetch_public_core.py`，详见 [内核来源说明](docs/MIHOMO.md)。
- 只有同包名、同发布签名且 `versionCode` 更高的 APK 才能覆盖安装。早期调试签名版若与正式签名不同，先按现有功能备份所需资料，再考虑迁移；不要为测试直接卸载旧版，卸载可能清除应用数据。
- 维护者发布前请阅读 [`docs/ANDROID_RELEASE.md`](docs/ANDROID_RELEASE.md)。推送源码不会自动公开 APK；稳定版发布后，用户在下次打开 App 或手动检查时可看到更新，App 不会静默安装。

## 开源协议

本项目遵循 [AGPL v3.0](https://github.com/y1cwsqs/y-manwa/blob/main/LICENSE) 协议，使用者必须严格遵守该协议的相关条款。

本应用为非官方客户端。使用者须自负合规审查责任，确保自身行为符合所访问平台的服务条款及适用法律。

本应用仅供年满 18 周岁的成年人使用。

本项目按“现状（As-Is）”提供，开发者不保证程序运行的连续性、稳定性或安全性。开发者不对因使用本项目而导致的任何形式的损失、损害、账号异常或法律纠纷承担任何法律责任。开发者不对他人使用本软件而产生的任何问题承担责任。下载、安装或运行本项目即视为您已阅读、理解并完全同意本免责声明的所有条款。

## 鸣谢

[JMComicX](https://github.com/Sakura-TWT/JMComicX)

本项目参考了以上项目。

如果本项目对你有帮助，欢迎点亮 Star ⭐
