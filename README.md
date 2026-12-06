# 记事本 QuickNote

零依赖、纯本地的 Android 记事本。

功能：
- 笔记列表（点击打开，长按删除）
- 文字编辑：选中文字后可 **加粗 / 斜体 / 下划线 / 字号 +- / 颜色**
- 插入图片（自动缩小到长边 1280px、JPEG 85%，保存在应用私有目录）
- 无需任何权限、无网络访问、无第三方库，数据只存在本机

## 获取 APK（三选一）

### A. GitHub 云端构建（不用装任何东西）
1. 把本目录推送到你自己的 GitHub 仓库
2. 打开仓库的 Actions → Build APK → 等待完成
3. 在运行结果底部的 Artifacts 下载 `QuickNote-apk`，解压得到 `app-release.apk`

### B. Android Studio
用 Android Studio 打开本目录，Build → Build Bundle(s)/APK(s) → Build APK(s)，
或选择 release 变体构建（体积最小）。

### C. 命令行（已装 JDK 17 和 Android SDK）
```
./gradlew assembleRelease
```
产物：`app/build/outputs/apk/release/app-release.apk`

> release 包使用 debug 证书签名，仅供自用安装；要上架应用商店请换成自己的签名。
> 预计 APK 体积约 20–40 KB 量级（无依赖 + R8 缩减）。
