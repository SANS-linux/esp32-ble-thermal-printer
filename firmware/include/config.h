#pragma once
//led
#define PIN_LED 18
//buttom
#define PIN_KEY 5
//短按时间为 < 1s
#define SHORT_PRESS_TIME 1000
//电量ADC引脚
#define PIN_BATTERY_ADC 34
//分辨率为12bits (0-4095)
#define BATTERY_ADC_BIT 12
//蓝牙
#define BLE_NAME "Mini-Printer"
#define SERVICE_UUID "4fafc201-1fb5-459e-8fcc-c5c9c331914b"         // 自定义打印服务UUID
#define CHARACTERISTIC_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"  // 自定义打印特征UUID
//缺纸检测引脚
#define PIN_PAPER 35
//打印头电源升压控制引脚
#define PIN_VHEN 17
#define PIN_TEMPERATURE 36
//设置分辨率为12bits (0-4095)
#define TEMPERATURE_ADC_BIT 12
//电机引脚
#define PIN_MOTOR_AP 23
#define PIN_MOTOR_AM 22
#define PIN_MOTOR_BP 21
#define PIN_MOTOR_BM 19
//打印头电源升压控制引脚

#define MOTOR_WAIT_TIME 2    //电机运行一步的时间 2ms/500Hz

//打印头数据引脚
#define PIN_SCK 15
#define PIN_SDA 13
//打印头数据锁存引脚
#define PIN_LAT 12
//通道引脚
//原厂 V3
#define PIN_STB1 26
#define PIN_STB2 27
#define PIN_STB3 14
#define PIN_STB4 32
#define PIN_STB5 33
#define PIN_STB6 25
#define PRINT_TIME 1700         //打印加热时间
#define PRINT_END_TIME 200      //冷却时间
#define LAT_TIME 1              //数据锁存时间

// 打印缓冲区，每行占384 （打印机的每行点数）÷ 8 = 48字节
#define PRINT_LINE_BYTES 48
#define PRINT_MAX_LINES 1000

// 打印头过温保护阈值（摄氏度）
#define PRINT_MAX_TEMP 65.0f
