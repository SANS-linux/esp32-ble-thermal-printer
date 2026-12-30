#include <Arduino.h>
#include "config.h"
#include "modules.h"
#include <atomic>

enum PrinterState
{
    IDLE,           // 空闲
    RECEIVING,      // 接收图片
    PRINTING,       // 正在打印
    FEEDING,        // 正在走纸
    ERROR_STATE     // 异常
};

static std::atomic<PrinterState> printer_state{IDLE};

void task_button(void *param)
{
    while(1)
    {
        key_check_run();

        vTaskDelay(pdMS_TO_TICKS(10));
    }
}

void task_monitor(void *param)
{
    while(1)
    {
        // 获取电量
        uint8_t battery = read_battery();

        // 获取温度
        float temp = get_adc_temperature();

        // 获取纸张状态
        paper_state_e paper = read_paper_status();

        // 获取打印机状态
        PrinterState state = printer_state.load();

        // 串口调试
        Serial.printf(
            "battery=%d temp=%.2f paper=%d state=%d\n",
            battery, temp, paper, state
        );

        // 蓝牙上报
        if(isfinite(temp) && temp >= 0 && temp <= 255)
        {
            //蓝牙协议需要这个类型，所以转换，也可以在内部统一转换
            ble_report( battery,(uint8_t)temp, (uint8_t)paper, (uint8_t)state);

        }

        vTaskDelay(pdMS_TO_TICKS(1000));
    }
}

void setup()
{
    Serial.begin(115200);

    // LED初始化
    em_led_init();

    // 按键初始化
    em_button_init();

    // 缺纸检测初始化
    em_paper_init();

    // 温度检测初始化
    em_temperature_init();

    // 打印模块初始化
    init_printer();

    // 初始化打印缓冲区
    if(!print_buffer_init())
    {
    Serial.println("Buffer init failed");

    while(1)
    {
        //初始化失败的话防止其进行下去
        delay(1000);
    }
    }

    // 蓝牙初始化
    init_ble();

    // 创建按键任务
    xTaskCreate(task_button,"button",4096,NULL,2,NULL);

    // 创建状态检测任务
    xTaskCreate(task_monitor,"monitor",8192,NULL,1,NULL);
    em_led_set_status(LED_ON);

    Serial.println("System Init Success");
}

void loop()
{
    //防止你反复触发
    static bool last_press = false;

    // 获取当前长按状态
    bool press = get_button_long_press();
    //读取原子
    switch(printer_state.load())
    {
        case IDLE:
                {
                if(ble_receive_error())
                {
                    printer_state = ERROR_STATE;
                }
                else if(ble_receive_finished())
                {
                    uint16_t count = 0;

                    // 获取缓存行数
                    if(!print_buffer_get_count(count))
                        break;

                    // 检查是否有有效数据
                    if(count == 0)
                    {
                        printer_state = ERROR_STATE;
                        break;
                    }

                    // 检查是否有纸
                    if(read_paper_status() == PAPER_STATUS_LACK)
                    {
                        printer_state = ERROR_STATE;
                        break;
                    }

                    // 检查温度
                    float temp = get_adc_temperature();

                    if(!isfinite(temp) || temp < 0 ||
                       temp >= PRINT_MAX_TEMP)
                    {
                        printer_state = ERROR_STATE;
                        break;
                    }

                    // 开启打印电源
                    init_printing();

                                // 切换到打印状态
                    printer_state = PRINTING;

                    Serial.println("开始打印");
                }

                // 保留之前的长按走纸逻辑，用于出纸
                else if(press && !last_press)
                {
                    if(read_paper_status() == PAPER_STATUS_NORMAL)
                    {
                        motor_start();
                        printer_state = FEEDING;
                    }
                }

                break;
            }

        case RECEIVING:
            // 等待图片接收完成
            break;

        case PRINTING:
                    {
            // 检查缺纸
            if(get_paper_status() == PAPER_STATUS_LACK)
            {
                printer_stop();
                printer_state = ERROR_STATE;
                break;
            }

            // 检查温度
            float temp = get_adc_temperature();

            //isfinite用于检查浮点数是否正常
            if(!isfinite(temp) || temp < 0 ||
               temp >= PRINT_MAX_TEMP)
            {
                printer_stop();
                printer_state = ERROR_STATE;
                break;
            }

            // 获取剩余行数
            uint16_t count = 0;

            if(!print_buffer_get_count(count))
            {
                printer_stop();
                printer_state = ERROR_STATE;
                break;
            }

            // 打印完成
            if(count == 0)
            {
                printer_stop();
            //重置蓝牙接收状态
            if(ble_receive_reset())
            {
                printer_state = IDLE;
                Serial.println("打印完成");
            }
            else
            {
                printer_state = ERROR_STATE;
            }

            break;
            }

    // 读取并打印一行
    if(!printer_process_line())
    {
        printer_stop();
        printer_state = ERROR_STATE;
    }

    break;
}

        case FEEDING:
             // 松开按键,缺纸检测
            if(!press || get_paper_status() == PAPER_STATUS_LACK)
            {
                motor_stop();

                printer_state = IDLE;

                Serial.println("停止走纸");
            }
            break;

        case ERROR_STATE:
                        {
                        //用于反复进入
                        static bool error_handled = false;

                        if(!error_handled)
                        {
                            // 停止打印及电机
                            printer_stop();

                            // 关闭指示灯
                            em_led_set_status(LED_OFF);

                            Serial.println("设备异常，停止打印");

                            error_handled = true;
                        }

                        // 长按确认恢复
                        if(press && !last_press)
                        {
                            float temp = get_adc_temperature();

                            if(read_paper_status() == PAPER_STATUS_NORMAL &&
                               isfinite(temp) &&
                               temp >= 0 &&
                               temp < PRINT_MAX_TEMP &&
                               ble_receive_reset())
                            {
                                error_handled = false;

                                em_led_set_status(LED_ON);

                                printer_state = IDLE;

                                Serial.println("设备恢复正常");
                            }
                        }

                        break;
                        }

}
    last_press = press;
    delay(1);
}
