# Android 稳定更新

更新频道：<https://github.com/y1cwsqs/y-manwa/releases>。客户端只认固定仓库内的稳定版本与 `android.arm64.apk`。源码发布与二进制发布分开：推送 `main` 不会发 APK；确认发布后维护者手动运行 **Publish Android update**。

## 一次性配置

1. 已核实此前本机发出的包使用 Android Debug 证书，其 SHA-256 为 `d961a1076cbf94446de5c15349da0750573f0c5d5e2550593a06cc34e2878bc6`。为保留这批安装的覆盖能力，当前发行沿用相同密钥身份，并将其迁入随机强密码的专用发行密钥库，由受限 GitHub 环境保管。更改密钥库密码不改变证书，也不能把已泄露的签名密钥变安全。其他来源的旧包仍需实际对照签名。不要轮换密钥来“修复”覆盖安装，维护受控、加密的离线备份；泄露过的 GitHub 密码和订阅单独撤销或更换。
2. 在仓库 **Settings → Environments** 建立 `android-release`，仅允许 `main` 部署。在账户方案支持时，开启所需审核人及阻止发起人自审。
3. 通过 GitHub 的官方界面在该环境中配置 `Y_MANWA_KEYSTORE_BASE64`、`Y_MANWA_STORE_PASSWORD`、`Y_MANWA_KEY_ALIAS` 和 `Y_MANWA_KEY_PASSWORD` 四个环境秘密。密钥文件的 Base64 不是加密；不要发到聊天、提交到仓库或打印到日志。配置变量 `Y_MANWA_CERT_SHA256` 为公开签名证书的 SHA-256（64 位十六进制字符，不带分隔符）。证书摘要可从自己已经签名的合法 APK 用 Android SDK 官方工具查看。

## 每次发布

1. 先测试，并在 `AppMeta.kt` 同时提高 `APP_VERSION`（稳定 `X.Y.Z`）和 `APP_VERSION_CODE`，提交到同一 `main`。不要把旧构建重命名成新版本，也不要用 `git push --tags` 提前发布。
2. 审核源码和资源，签名密钥、GitHub 凭据、个人 APK 及设备本地资源必须排除。按维护者的明确授权，发行版包含原默认代理订阅，用户自定义订阅优先；默认链接会随源码与 APK 公开。工作流从指定的 `main` 提交构建签名包，验证签名证书、包名、版本和 ARM64 架构，并获取固定版本官方内核与对应源码、许可证。
3. 在 **Actions → Publish Android update → Run workflow** 选 `main`，填写如 `1.0.2`（不带 `v`）。工作流将已验证的 APK 上传到草稿，上传成功后才公开稳定 Release。失败时不要用未验证 APK 补传；如留下草稿，先核对草稿和标签再决定是否由维护者清理。
4. 无登录打开 Releases 页，确认 `vX.Y.Z` 的资产包含 `android.arm64.apk`。用干净设备安装。若有同签名旧版，再用旧版测试「检查更新 → 下载 → Android 系统确认 → 保留数据覆盖安装」。浏览器下载也应提供同一个签名资产。

GitHub Releases 并非系统推送服务，App 下次打开或用户手动检查时才发现新版本。内核来源、固定版本和对应源码详见 [MIHOMO.md](MIHOMO.md)，公开 Release 同时提供内核源码与许可证。
