# Mock My GPS · AMap · Contributing

[中文](README-AMap.md) · [English](README.md) · [Issues](https://github.com/lancer-1991/MockMyGpsAmap/issues/new/choose)

## 复现问题 · Reproduce

从 examples 中的示例开始，说明预期和实际结果。请勿上传密钥、签名文件、设备标识或真实轨迹。

Start with the supplied example. Describe expected and actual behavior. Keep API keys, signing material, device IDs and real location histories private.

- Android 版本和授权步骤 / Android version and permission sequence

## 验证 · Verify

在仓库根目录执行。Python 3.12 和 JDK 17，java 与 javac 需加入 PATH。建议使用独立的 Python 虚拟环境。

Run from the repository root with Python 3.12 and JDK 17 with java and javac on PATH. Isolate Python dependencies in a virtual environment.

```powershell
python examples/offline.py
```

基于 Warren Bank 的 Android-Mock-Location，沿用 GPL-2.0。未包含密钥、SDK 或 APK。未验证真机和在线搜索。

Based on Android-Mock-Location by Warren Bank under GPL-2.0. No key, SDK or APK included. Device behavior and live search are outside these checks.

## Pull request

一次修改聚焦一个问题，补充回归测试。提交前检查 git diff --cached，列出已测试的平台和仍待验证的部分。

Keep changes focused and include a regression test. Review the staged diff and identify tested platforms and gaps.
