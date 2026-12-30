#include <Arduino.h>
#include "config.h"
#include "modules.h"
#include <atomic>
static bool keyIsPress = false;
static unsigned long clicktime = 0;
//原子变量，所属standard，类型bool，变量名字，初始化
static std::atomic<bool> longPressIsStart{false};

void key_check_run(){
  //消抖
  if(keyIsPress == false){
    if(digitalRead(PIN_KEY) == LOW){
      delay(10);
      if(digitalRead(PIN_KEY) == LOW){
        keyIsPress = true;
        //获取当前运行时间，给后面触发是否长按
        clicktime = millis();
      }
    }
  }
  if(keyIsPress == true){
    if(digitalRead(PIN_KEY) == HIGH){
        //长按是否触发
      if(longPressIsStart){
        Serial.printf("long click free\n");
        //c++里面可以直接赋值，等于拿出来的store和load
        longPressIsStart = false;
      }else{
        Serial.printf("short click\n");
      }
      keyIsPress = false;
    }else{
        //依旧按着
      if(millis() - clicktime > SHORT_PRESS_TIME){
        if(longPressIsStart == false){
          Serial.printf("long click\n");
          longPressIsStart = true;
        }
      }
    }
  }
}
void em_button_init()
{
    pinMode(PIN_KEY,INPUT);
}
//返回原子变量
bool get_button_long_press()
{
    return longPressIsStart.load();
}
