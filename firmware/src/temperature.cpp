#include <Arduino.h>
#include "config.h"
#include "modules.h"

/**
 * @brief 阻值转换温度
 *
 * @param Rt 热敏电阻阻值
 * @return float 返回摄氏度温度
 */
static float em_temp_calculate(float Rt)
{
    float T2 = 273.15 + 25;
    float Rp = 30000; // 30k
    float Bx = 3950; // B值
    float Ka = 273.15;
    float temp = 0.0f;

    temp = 1 / (log(Rt / Rp) / Bx + 1 / T2) - Ka + 0.5;
    return temp;
}

/**
 * @brief Get the adc temperatrue object
 *
 * @return float
 */
float get_adc_temperature(){
  float temp = 0.0f;
  float Rt=0;
  float vol=0;
  //直接读取电压
  vol = analogReadMilliVolts(PIN_TEMPERATURE)/1000.0;
  //电压转换为阻值 原理图为10k 1%精度  vol/VCC=Rt/(R+Rt)  vol/3.3=Rt/(10000+Rt)
  Rt=(vol*10000)/(3.3-vol);
  temp = em_temp_calculate(Rt);
  return temp;
}

static void em_adc_test(){
  float Rt=0;
  Rt = 60000; //60k 10°C
  float temp = 0.0f;
  temp = em_temp_calculate(Rt);
  Serial.printf("temp = %f\n",temp);
}

void em_temperature_init(){
    pinMode(PIN_VHEN, OUTPUT);
    digitalWrite(PIN_VHEN, LOW);
    analogReadResolution(TEMPERATURE_ADC_BIT);
}
