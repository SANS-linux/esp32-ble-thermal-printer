#include <Arduino.h>
#include "config.h"
#include "modules.h"

void adc_init() {
  //之前没有机械开关，
  //所以用了个IO控制mos管来打开电量检测功能，后面加了开关后，这个mos管不需要了，所以这个io可以不用啦
  //digitalWrite(PIN_ADC_EN, LOW);
  //默认分辨率也是12bit，可以不设置
  // analogReadResolution(BATTERY_ADC_BIT);
}

/**
 * @brief 获取ADC引脚电压值，可根据需要加入滤波算法
 *
 * @return int
 */
int get_adc_volts(){
    int data = 0;
    //根据ADC算出Vout电压ADC值，ADC值/4095 ≈ 电压值/3.3，该方式与实测电压值有误差，需校准
    //Vout = analogRead(BAT_PIN)* 3.3/ 4095.0;
    //获取IO口电压值
    data = analogReadMilliVolts(PIN_BATTERY_ADC);
    return data;
}

uint8_t read_battery()
{
    //根据公式Vout = Vbat * R2 / (R1 + R2)，可以算出Vbat电压 Vbat = Vout*(10+10)/10
    //电池满电4.2V，没电按3.3V算，就可以根据比例换算出实际的剩余电量
    //map为映射函数，把值从一个区间映射到另一个区间
    int battery = map(get_adc_volts()*2,3300,4200,0,100);
    battery = constrain(battery, 0, 100);
    Serial.printf("battery = %d\n",battery);
    return battery;
}
