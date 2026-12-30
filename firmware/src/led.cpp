#include <Arduino.h>
#include "config.h"
#include "modules.h"

/*
 * LED闪烁控制
 * ms-闪烁间隔
*/
void em_led_flash(int ms){
    digitalWrite(PIN_LED, 0);
    delay(ms);
    digitalWrite(PIN_LED, 1);
    delay(ms);
    digitalWrite(PIN_LED, 0);
    delay(ms);
    digitalWrite(PIN_LED, 1);
    delay(ms);
}

/**
 * status 0-关 1-开 2-。。。
 */
void em_led_set_status(LED_STATUS status)
{
  switch (status)
  {
  case LED_OFF:
    digitalWrite(PIN_LED, 1);
    break;
  case LED_ON:
    digitalWrite(PIN_LED, 0);
    break;
  case LED_LOW_FLASH:
    em_led_flash(1000);
    break;
  case LED_QUICK_FLASH:
    em_led_flash(200);
    break;
  default:
    break;
  }
}
void em_led_init()
{
    pinMode(PIN_LED, OUTPUT);
    digitalWrite(PIN_LED, HIGH);
}
