# 无硬件测试与上板验证

[返回项目](../README.md)

## 本地运行

在仓库根目录执行。图像和分包测试只依赖 JDK，可使用 JDK 11 或 17，无需 Android 手机和打印机。

```sh
cd android
mkdir -p build/checks
javac -encoding UTF-8 --release 8 -d build/checks app/src/main/java/cn/paperlink/mini/Protocol.java app/src/main/java/cn/paperlink/mini/Raster.java tests/ProtocolTest.java tests/RasterTest.java tests/ClaritySample.java
java -cp build/checks cn.paperlink.mini.ProtocolTest
java -cp build/checks cn.paperlink.mini.RasterTest
java -cp build/checks cn.paperlink.mini.ClaritySample build/clarity.png
```

上面的命令适用于 Bash。PowerShell 可将创建目录的一行换成 `New-Item -ItemType Directory -Force build/checks`。合成图的字形取决于本机字体。

## 检查内容

| 测试 | 输入 | 检查项 |
| --- | --- | --- |
| [ProtocolTest](../android/tests/ProtocolTest.java) | 200、411、1000 行，MTU 从 23 到 517，两种发送模式 | 包长、避开指令包长度、跨包拼行、重组字节相同 |
| 同上 | 黑点位于首尾和字节边界 | 高位在前，保留 40 行空白走纸，拒绝超长和全白图 |
| [RasterTest](../android/tests/RasterTest.java) | 黑白、灰阶、细线和合成图 | 旋转、裁剪、反色、四种转换模式、预览与输出按位一致 |
| [ClaritySample](../android/tests/ClaritySample.java) | 相同输入，不同增强强度 | 输出 [点阵对照图](clarity.png)，供肉眼对照 |

411 行总计 19728 字节。MTU 为 517 时合并包仍限 240 字节，因此是 82 个满包和 1 个 48 字节尾包。逐行发送时为 411 个包。两种模式都另发一个结束包。

```text
411 rows @517 fast=false packets=411
411 rows @517 fast=true packets=83
```

## 上板复核清单

1. 在 `firmware` 下运行 `pio run`，核对板型与接线后再上传。串口以 115200 查看 `battery`、`temp`、`paper` 和 `state`。
2. 确认纸张状态能随装纸变化。空闲时长按按键，检查走纸、松开停止。
3. 连接手机，在同一台机器上先发短试印图，再发相册图。保留预览与纸面对比，记录接收、开始打印、回到空闲的时间。
4. 对同一张图分别关闭与开启多行合并，记录实际协商的 MTU、写入数和耗时。分别统计传输时间与机械打印时间。

本地测试只覆盖手机端算法和数据格式。电机方向、加热、传感器与实际 BLE 时延需要在目标设备上复核。
