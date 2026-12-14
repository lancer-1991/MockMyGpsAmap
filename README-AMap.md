# 模拟我的GPS·高德版

[English](README.md) · [上游项目说明](README-UPSTREAM.md) · [GPL-2.0 许可证](LICENSE.txt) · [Contributing](CONTRIBUTING.md) · [v2.5.3-amap.3](CHANGELOG.md)

本项目基于 Warren Bank 的 [Android-Mock-Location service/v02.05.03](https://github.com/warren-bank/Android-Mock-Location/tree/142eb1b0262a3a17a34bc8266ca306c317e853b0)，在原版固定位置页增加高德地图选点、地名搜索和首次设置向导。应用使用 Android 标准模拟定位接口，适用于在测试设备上验证位置相关功能。系统会标记模拟位置。

## 无密钥离线示例

用 [Python 脚本](examples/offline.py)在临时目录编译 Java 测试，无需 Android SDK、设备或高德密钥。

| 场景 | 预期结果 |
| --- | --- |
| 给虚构点增加固定偏移后反算 | 回到原始点，误差小于 0.01 米 |
| 用户取消设置，稍后再授权 | 定位保持停止 |
| 用户主动完成一次设置 | 启动请求只消费一次 |

这里的误差来自合成函数测试，不代表手机定位精度。

运行方式见[贡献指南](CONTRIBUTING.md)。

## 使用

当前版本 `2.5.3-amap.3` 在高德地图选点页增加了地名和地址搜索。

1. 首次打开点击“完成首次设置”。向导会显示模拟定位应用选择、精确位置权限、手机位置服务和可选悬浮窗权限的状态，缺哪一步就打开相应系统页面。
2. 在系统开发者选项中选择“模拟我的GPS·高德版”。开发者选项未启用时，向导提供“关于手机”入口和版本号连续点击的说明。
3. 打开“在高德地图上选点”。本版首次加载地图时会显示更新后的服务说明。点击顶部“搜索地名或地址”，输入地名后点“搜索”或使用键盘搜索键。高德会收到本次查询的关键词。同名地点可加上城市名查找。点选结果后可以拖动地图微调，也可直接在地图上点选。点击“使用这个位置”后，应用将高德 GCJ-02 坐标转换为 WGS84 坐标回填。
4. 回到固定位置页点击大按钮“开始定位”，运行时同一按钮变成“停止定位”。已选位置会记住，日常无需重复设置。
5. 运行中重新选点后，点击“应用新位置”。选点本身不会直接改变正在运行的模拟位置。

用户先点击“开始定位”但设置不完整时，会进入设置向导；只有设置齐全且用户点击“完成并开始定位”后才继续原先的启动请求。中途取消、只查看设置、进程重建、权限仍不完整均不会自动启动。

悬浮窗是操纵杆：上下左右改变纬度或经度，拖动中央区域可移动窗口。主页面可直接勾选或取消“显示悬浮操纵杆”；关闭时不要求悬浮窗授权。新装应用默认关闭操纵杆，升级时保留已有用户的选择。“运行与更新设置”内的模拟次数设为 0 表示持续到手动停止，更新间隔单位为毫秒。

## 修改与检查

- 使用随地图 SDK 提供的高德 Android 搜索 SDK 9.8.1 和原有 Android Key。优先显示地点名称及所在地区、街道，缺少有效地点时尝试地址匹配。取消或编辑搜索内容会使未完成的结果失效。
- 增加 MapPickerActivity、高德 SDK 坐标转换、数值逆转换及地图标记资源。
- AospMainActivity 统一接收地图返回值，避免子 ActivityGroup 丢失回填。
- FixedPositionActivity 保存待选坐标，返回地图、进入设置或重新打开应用时保留草稿；开始或更新操作仍由用户触发。
- 固定位置页面增加选点按钮、使用说明和悬浮窗设置按钮。
- 保留上游原有定位服务、操纵杆、书签和行程模拟实现。
- 增加 SetupFlow 启动授权状态机、SetupActivity 设置向导和实时权限状态读取；操纵杆偏好更新会核对悬浮窗权限。

## 构建

构建环境为 64 位 Windows、PowerShell 和 Python 3.10 及以上版本。高德版支持 Android 12 及以上的 ARM 设备，使用 `python tools/build_amap.py` 构建。完整 PowerShell 命令见[英文构建指南](README.md#build-on-windows)。

先运行 `python tools/bootstrap.py` 准备本地工具链。按构建指南生成调试证书，用证书 SHA-1 和包名 `com.locationlab.fixedpoint` 申请[高德 Android Key](https://lbs.amap.com/api/android-sdk/guide/create-project/get-key)，并将密钥写入 `.local/amap-key.txt`。构建脚本从 Maven Central 下载指定版本的高德 SDK 并校验。APK 内含客户端密钥，请自行配置包名和签名限制。后续覆盖安装需要保留相同签名。

Gson 使用上游的 2.8.6 版本：从 `https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.8.6/gson-2.8.6.jar` 下载到 `.dependencies/gson-2.8.6.jar`。SHA256 为 `c8fb4839054d280b3033f800d1f5a97de2f028eb8ba2eb458ad287e536f3f25f`。

构建会执行五项坐标转换测试、十五项设置流程检查、九项搜索结果和错误提示检查、APK 签名与对齐检查，以及地图资源和原生库完整性检查。安装包、校验值、构建记录位于 output/。运行 `python tools/package_source.py` 可生成排除密钥、私有诊断和工具链的源码包。
