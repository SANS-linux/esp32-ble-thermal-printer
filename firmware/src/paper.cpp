#include <Arduino.h>
#include "config.h"
#include "modules.h"

static volatile paper_state_e status = PAPER_STATUS_NORMAL;

paper_state_e read_paper_status()
{
    if(digitalRead(PIN_PAPER) == PAPER_STATUS_NORMAL){
      Serial.printf("PAPER_STATUS_NORMAL\n");
      status = PAPER_STATUS_NORMAL;
    }else{
      Serial.printf("PAPER_STATUS_LACK\n");
      status = PAPER_STATUS_LACK;
    }
    return status;
}

void ARDUINO_ISR_ATTR paper_isr()
{
    //此处不可执行耗时操作
    //Serial.printf("PAPER_STATUS_LACK\n");
    status = PAPER_STATUS_LACK;
}

void em_paper_init()
{
    pinMode(PIN_VHEN, OUTPUT);
    digitalWrite(PIN_VHEN, LOW);
    //缺纸IO初始化
    pinMode(PIN_PAPER, INPUT);
    attachInterrupt(PIN_PAPER, paper_isr, RISING);
}
paper_state_e get_paper_status()
{
  return status;
}
