# ESP32 蓝牙热敏打印机

用 Android 手机选图、裁剪并预览黑白点阵，通过 BLE 发给 ESP32。打印机收到完整任务后，按行控制热敏头和步进电机。手机端可以查看电量、温度和纸张状态，机身按键支持长按走纸。

**ESP32 · Arduino · FreeRTOS · BLE GATT · SPI · Android / Java**

[固件入口](firmware/src/main.cpp) · [手机端](android/) · [蓝牙协议与时序](docs/protocol.md) · [测试与复现](docs/tests.md)

<!-- 演示视频：录好后将 GitHub 附件链接粘贴到此处，替换本行。建议从手机预览拍到实际出纸。 -->

## 一张图片如何变成热敏纸上的点

```mermaid
flowchart LR
  A["Android 选图、裁剪"] --> B["384 点宽的黑白预览"]
  B --> C["打包并按 MTU 分包"]
  C -->|BLE 写入| D["ESP32 拼成 48 字节一行"]
  D --> E["环形缓冲区"]
  E -->|收到 A6 且检查通过| F["SPI 移位与 LAT 锁存"]
  F --> G["六组加热与电机走纸"]
  H["温度、纸张、电量、工作状态"] -->|BLE 通知| A
```

- **图像转换**　[Raster.java](android/app/src/main/java/cn/paperlink/mini/Raster.java) 支持文字阈值、照片误差扩散、动漫和线稿模式。发送时直接打包预览点阵，黑点为 1，每行 384 位，共 48 字节。
- **接收与缓存**　[ble.cpp](firmware/src/ble.cpp) 跨包拼行，[print_buffer.cpp](firmware/src/print_buffer.cpp) 用互斥锁保护 1000 行缓冲区。结束包到达后先检查是否残留半行，再由主循环检查行数、纸张与温度。
- **打印与走纸**　[printer.cpp](firmware/src/printer.cpp) 先发送并锁存点阵，电机走一步。随后依次驱动六组加热通道，每两组再走一步，一行共四步。
- **任务分工**　主循环管理打印、手动走纸与异常恢复。两个 FreeRTOS 任务分别处理按键和状态采集，后者约每秒上报一次。

## 为什么要合并多行

手机按行进行有响应写入时，每一行都要等待写入回调。客户端会根据协商得到的 MTU 计算有效载荷，优先发送完整行，每包最多 240 字节。ESP32 仍按 48 字节拼行。

**本地分包测试**使用相同的 411 行点阵，MTU 设为 517，结束指令单独发送。

| 发送方式 | 每包上限 | 数据包数 | 重组比对 |
| --- | ---: | ---: | --- |
| 逐行 | 48 字节 | 411 | 逐字节一致 |
| 合并多行 | 240 字节 | 83 | 逐字节一致 |

合并后少写 328 次，**数据写入次数减少约 79.8%**。该测试统计应用层分包数量，实际传输耗时还取决于连接间隔、手机系统与设备响应时间。[复现方法](docs/tests.md)

## 点阵效果

下图由 [ClaritySample.java](android/tests/ClaritySample.java) 调用手机端相同的图像处理代码生成。左右两列使用同一组测试输入。实际纸面效果还会受到打印头和热敏纸影响。

![文字、细线和暗部层次的清晰度对照](docs/clarity.png)

## 快速开始

### 1. 编译 ESP32 固件

用 VS Code 的 PlatformIO 打开 [firmware](firmware/) 目录。也可在仓库根目录执行以下命令，仅编译时无需连接设备。

```sh
cd firmware
pio run -e esp32dev
```

[platformio.ini](firmware/platformio.ini) 固定使用 `espressif32@5.2.0`、`esp32dev` 和 Arduino 框架。串口波特率为 115200，端口由 PlatformIO 探测。

**上板前**请对照实际电路和机芯手册核对 [config.h](firmware/include/config.h) 中的 GPIO、加热时序、热敏电阻参数及温度阈值。此配置针对项目所用硬件，切勿直接用于引脚或规格不同的机芯。断电后再插拔排线。

```sh
# 在 firmware 目录，核对目标板和串口后执行
pio run -e esp32dev -t upload
pio device monitor -b 115200
```

### 2. 运行 Android 客户端

用 Android Studio 打开 [android](android/)，安装 Android SDK 34，使用 JDK 17 和与 AGP 8.5.2 对应的 Gradle 8.7。仓库未附 Gradle Wrapper。如已安装对应版本的 Gradle，可在 `android` 目录执行 `gradle :app:assembleDebug`，也可在 IDE 中配置本地 Gradle 后运行。

在 Android 12 及以上真机上打开蓝牙，授权“附近设备”。在应用内搜索 `Mini-Printer`，连接并等待温度、纸张和工作状态同步。装好热敏纸，确认有纸、空闲后，从“试印图”开始。

### 3. 排查常见现象

| 现象 | 检查方法 |
| --- | --- |
| 系统蓝牙页显示“已保存” | 在应用内建立 GATT 连接，检查是否已订阅状态通知。 |
| 装纸仍显示缺纸 | 比对串口状态，断电检查机芯排线和锁扣。实机调试时，重新插紧排线后检测恢复正常。 |
| 数据已发送，仍未走纸 | 检查独立的 A6 结束包、末行完整性和状态码。写入回调成功仅表示该次写入完成。 |
| 传输中断或任务状态未确认 | 确认没有正在执行的打印后，重启打印机清空残留数据，再按应用提示清除任务标记并重新连接。 |

## 项目范围

参考热敏打印机教程完成原理图复绘、元件焊接和整机联调，固件围绕 BLE 接收、缓存、打印时序及状态管理组织。Android 客户端 PaperLink 1.3 借助 Codex 开发，随仓库提供源码和本地测试。未包含课程资料、原厂固件、签名文件及个人照片。

单次任务最多 1000 行，客户端预留 40 行空白走纸，图像最多 960 行。当前固件在收到结束指令后开始打印。协议没有任务编号和整图校验，断线后也不会自动清空半包。[协议边界与改进方向](docs/protocol.md#当前边界)
