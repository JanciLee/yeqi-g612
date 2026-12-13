# 夜栖 · G612

一款通过低功耗蓝牙（BLE）直连 G612 双人智能床垫的 Android 本地控制器。左右各 6 个分区，可以分别查看实时气压、微调软硬度，或保存两个人各自的设定。应用不需要账号、云服务或网络权限。

> **使用前请确认硬件兼容性与安全限位。** 本项目是个人维护的社区开源 MVP，与原厂无关联，未经原厂认证。设备名称和服务 UUID 不足以证明固件兼容。软件限位不能替代硬件保护，设定回读也不代表实际压力已经稳定。

从 [Releases](https://github.com/JanciLee/yeqi-g612/releases) 下载并安装 `yeqi-g612-v*.apk`（Debug 签名，适用于 Android 8–15）。

## 从连接到调节

1. **连接**：在「设备」点「扫描 / 更换床垫」，核对设备后选择「连接并绑定」。Android 8–11 扫描需要定位权限并打开系统定位；Android 12 及以上需要附近设备权限。订阅通知成功后才会保存绑定。
2. **查看**：在「床席」页切换整床、左侧或右侧，用「压力图」比较实时压力与目标设定。单区每次调节 500 Pa，长按不连发。可独立锁定左右侧，也可开启宠物锁。
   - **方向校准**：在「设备」中按摆放方向开启左右镜像或首尾翻转（默认均关闭）。校准本身不会调压。分区名、单侧锁和预设跟随屏幕位置，恢复快照仍指向原物理通道。调节期间不可切换。
3. **批量调节**：在「预设」页选范围，再选柔（2000 Pa）、衡（4000 Pa）、实（6000 Pa）、自定义齐平值或已保存的预设。预览差异后长按 1 秒确认本批。超出限位的档位不可用。
4. **恢复或断开**：「回溯上一步」仅针对上一批已确认且当前值仍匹配的分区。切换到其他控制器前请先手动断开；此后需点「重新连接」才能恢复连接。

## 为什么不连续发送指令？

床垫接收的是**相对增减**指令。若指令已经生效但回调丢失，盲目重试可能多调一步。因此应用在无法确认结果时停止后续写入，而不是猜测设备状态。

| 环节 | 约束 |
| --- | --- |
| 连接同步 | 两侧压力均有效，且收到至少两帧一致的设定，间隔 ≥300 ms。任一侧压力或设定超过 3 秒未更新即禁写。 |
| 目标检查 | 默认软限位 1500–6500 Pa，可配置范围 1500–7500 Pa。所有调节和恢复都检查锁、目标与中间步骤。软件范围不是硬件安全认证。 |
| 执行确认 | 同一时间只允许一条在途指令。写入成功且完整设定回读符合预期，才允许下一步；异常或超时不自动重发。 |
| 节流与快照 | 步间至少 1.5 秒，滚动 5 分钟最多 24 步。按侧分批，每批最多 12 步，写前保存快照，剩余步骤需再次确认。 |
| 切后台与断线 | 前台服务尽量维持连接，退到后台即停止后续调节。意外断线按 1、2、4、8 秒退避重连，之后保持 8 秒间隔；重新同步，不续跑旧任务。 |

**「停止后续调节」不是硬件急停**，无法撤回已发出的指令。请勿同时使用多个控制端；外部操作若与在途指令完全相同，应用无法区分两者。

## 构建与测试

准备 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。设置 `JAVA_HOME`、`ANDROID_HOME`，也可在 `android-app/local.properties` 中用 `sdk.dir` 指定 SDK。首次构建需联网下载 Gradle 和依赖，不需要另装 Gradle、Python 或连接床垫。

在仓库根目录执行：

```powershell
cd android-app
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

macOS / Linux 在 `android-app/` 内运行 `./gradlew :app:testDebugUnitTest :app:assembleDebug`。也可用 Android Studio 打开 `android-app/`，在支持 BLE 的 Android 8.0（API 26）或更高版本设备上运行。

- 调试 APK：`android-app/app/build/outputs/apk/debug/app-debug.apk`
- 单测报告：`android-app/app/build/reports/tests/testDebugUnitTest/index.html`
- JVM 测试覆盖协议回放、控制引擎、连接会话和四种方向校准组合。控制器测试使用测试源集中的模拟时钟、内存偏好设置和离线传输替身，不访问真实蓝牙设备，不替代实机验证。

## 架构与协议

Android 代码位于 [`android-app/app/src/main/java/local/g612/`](android-app/app/src/main/java/local/g612/)。

| 层 | 职责 |
| --- | --- |
| `ui` | Kotlin / Jetpack Compose / Material 3 界面，展示状态、预览差异并收集确认。 |
| `Controller`、`ConnectionSession`、`ConnectionService`、`LocalStore` | 管理生命周期、重连、前台服务与本地持久化。 |
| `engine` | `SafetyGuard` 检查限位并规划批次，`ControlEngine` 串行执行、核对回读并管理冷却。 |
| `transport` | 通过 `MattressTransport` 隔离 BLE 扫描、GATT 订阅、写入及旧连接回调。 |
| `protocol` | 按连接组帧，校验长度、累加和与帧尾，编码单区微调。 |

G612 使用主服务 `FFF0`。`FFF1` 通知中的 `AA01` / `AA02` 是左右侧各 6 区压力帧（18 字节），`5555` 是完整设定帧（37 字节）。数值按大端序解读，帧尾为 `BBBB`。`FFF2` 使用带响应写入，指令为无换行的 ASCII：`L` / `R` 选侧，`A` / `S` 增减 500 Pa，`0`–`5` 选区。详见 [MVP 规格书](docs/MVP_SPEC.md)。

### 离线回放

测试从类路径读取[脱敏夹具](android-app/app/src/test/resources/fixtures/)。如需独立检查通知帧，在仓库根目录用 Python 3.8+ 运行以下命令，仅需标准库：

```sh
python tools/parse_g612.py android-app/app/src/test/resources/fixtures/g612_notify.jsonl
```

解析器只读取 JSONL 并向标准输出打印 JSON，不连接设备。可将输出与同目录的 `g612_notify.decoded.json` 比对。请勿在公开提交或问题报告中附上个人设备地址、原始日志或未脱敏截图。

## 许可

项目代码采用 [MIT License](LICENSE)。随附的 Gradle Wrapper 遵循其原有许可。
