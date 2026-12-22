# Mihomo：Android 发布准备

公开版使用 MetaCubeX 发布的 **Mihomo `v1.19.35`** Android ARM64 可执行文件，保留应用原有的代理配置功能。发行版按维护者的明确授权包含原默认订阅，链接随源码与 APK 公开；用户手动填写的订阅优先。设备本地资源及发行签名密钥独立保管。此内核仅适用于 `arm64-v8a`。

## 准备和校验

在一个**干净的发布工作树**根目录执行（Windows 也可将 `python3` 换成 `py -3`）：

```sh
python3 tools/fetch_public_core.py
python3 tools/fetch_public_core.py --verify
```

首次准备需要可访问 GitHub 的网络，仅使用 Python 3 标准库，不需登录或令牌，也不内置代理地址。如本机需要代理，请自行设置标准 `HTTPS_PROXY` 环境变量。请在支持硬链接的本地文件系统上执行（例如 NTFS）；生成文件在验证后以不覆盖的方式放入固定路径。脚本若发现已有文件与预期不一致，会报错，**不会覆盖**；不要用含有旧私用内核的工作树发布。`--verify` 只校验七个本地文件，不联网、不写入；缺失或不匹配即非零退出。

| 生成路径 | 用途 |
| --- | --- |
| `androidApp/src/main/jniLibs/arm64-v8a/libmihomo.so` | 官方 gzip 解压后按 APK 约定命名的可执行文件；内容不重新编译、不应被 strip |
| `androidApp/src/main/assets/licenses/mihomo.LICENSE.txt` | 打包入 APK 的上游 GPLv3 全文 |
| `androidApp/src/main/assets/licenses/mihomo.NOTICE.txt` | 打包入 APK 的出处、摘要、源码和构建说明 |
| `release-apk/third-party/mihomo-v1.19.35-source.tar.gz` | 与 APK 同一 GitHub Release 发布的固定提交源码归档 |
| `release-apk/third-party/mihomo.LICENSE.txt` | 与 APK 同发的上游 GPLv3 全文 |
| `release-apk/third-party/mihomo.NOTICE.txt` | 与 APK 同发的 Mihomo 声明 |
| `release-apk/third-party/mihomo-v1.19.35-ca-certificates.crt` | 与 APK 同发的官方构建所用公共 CA 输入补件 |

这些文件由发布流程生成，不提交到仓库。GitHub Release 发布 APK 时，在同一发布页提供上述源码归档、公共 CA 补件、许可和声明，不要只给 APK 或只给移动的分支链接。发布前校验 APK 中的 `lib/arm64-v8a/libmihomo.so` 及两个许可资源与生成文件一致。

## 上游来源及校验值

- 官方 Release：[MetaCubeX/mihomo v1.19.35](https://github.com/MetaCubeX/mihomo/releases/tag/v1.19.35)；[官方标签引用](https://api.github.com/repos/MetaCubeX/mihomo/git/ref/tags/v1.19.35)指向提交 [`af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0`](https://github.com/MetaCubeX/mihomo/commit/af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0)，官方 ELF 的 Go 构建信息也记录了这个 `vcs.revision`。
- 下载 [官方 Android ARM64 gzip](https://github.com/MetaCubeX/mihomo/releases/download/v1.19.35/mihomo-android-arm64-v8-v1.19.35.gz)、[固定提交源码归档](https://codeload.github.com/MetaCubeX/mihomo/tar.gz/af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0)和[固定提交 LICENSE](https://raw.githubusercontent.com/MetaCubeX/mihomo/af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0/LICENSE)。仅接受预期的 HTTPS 来源和固定字节；上游若重新压缩归档或替换内容，不会自动接受。

| 文件 | 大小（字节） | SHA-256 |
| --- | ---: | --- |
| 官方 Android ARM64 `.gz` | 21,771,566 | `e4392f29e9f9858772570c5bac5e5e21d64e8cd7794759c2fdffad17a3201824` |
| 解压后的原始 ELF | 64,060,568 | `e46bfa99847ccfd88e68cd5b3afc522d90b132fd7b699ea92f4527ef13f86a79` |
| 固定提交 `.tar.gz` | 1,308,120 | `d30a404516000f336457e2e06af3b810b9296795e8ec5ff108da38fbb18b5715` |
| 上游 `LICENSE` | 35,149 | `3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986` |
| 公共 CA 构建输入补件 | 167,431 | `27d413297de224e5934b43bc8232649295c8987ba71679f0259de8c665790698` |

## GPLv3 对应源码和构建信息

Mihomo 按其上游 **GNU GPL 第 3 版**许可分发。固定源码归档保留源码、原始许可、构建工作流和 Go 依赖清单（`go.mod`、`go.sum`）；脚本会校验独立下载的许可与归档中的许可完全一致。应用仅解压和改名，不修改上游 ELF。

[固定提交的官方构建工作流](https://github.com/MetaCubeX/mihomo/blob/af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0/.github/workflows/build.yml)使用 MetaCubeX 的 Go 1.26 工具链（ELF 内实测 `go1.26.12`）、Android NDK `r29-beta1` 和 `aarch64-linux-android34-clang`，设置 `GOOS=android`、`GOARCH=arm64`、`CGO_ENABLED=1`，以 `with_gvisor`、`-trimpath` 构建并由链接参数注入版本及构建时间。工作流还将构建机的系统 CA bundle 写入源树内的 `component/ca/ca-certificates.crt`；源码归档里这个文件是空占位，官方 ELF 的 Go 元数据确实标记 `vcs.modified=true`。这是一份已校验的官方发布资产，不是本项目的私用构建；源码包并不是独立、保证逐字节重现官方 ELF 的构建快照。

还原官方构建所用的精确 CA 输入时，解开源码归档，将同发的 `mihomo-v1.19.35-ca-certificates.crt` 复制到源码树的 `component/ca/ca-certificates.crt`；不要再运行工作流中更新 CA 的步骤，以免替换该输入。准备脚本从上表校验过的 ELF 偏移 `57570624`（从零计）读取固定的 `167431` 字节，并校验 112 张 PEM 证书边界及整个文件的 SHA-256。这是上游构建机的公共根证书，与本项目及用户环境中的证书、订阅或密钥无关。
