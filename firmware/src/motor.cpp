#include <Arduino.h>
#include "config.h"
#include "modules.h"
#include <Ticker.h>

static const uint8_t motor_table[8][4] =
    {
        {0, 1, 1, 0},
        {0, 0, 1, 0},
        {1, 0, 1, 0},
        {1, 0, 0, 0},
        {1, 0, 0, 1},
        {0, 0, 0, 1},
        {0, 1, 0, 1},
        {0, 1, 0, 0}};

static uint8_t motor_pos = 0;
//自带
static Ticker timer_motor;
//持续运行-定时器回调
static void timer_motor_callbackfun()
{
    motor_run();
}
//持续运行-开始
void motor_start()
{
    if (timer_motor.active() == false)
        timer_motor.attach_ms(MOTOR_WAIT_TIME, timer_motor_callbackfun);
}
//持续运行-关闭
void motor_stop()
{
    if (timer_motor.active())
        timer_motor.detach();

    digitalWrite(PIN_MOTOR_AP, 0);
    digitalWrite(PIN_MOTOR_AM, 0);
    digitalWrite(PIN_MOTOR_BP, 0);
    digitalWrite(PIN_MOTOR_BM, 0);
}
//指定步数运行
void motor_run_step(uint32_t steps)
{
    while (steps)
    {
        motor_run();
        delay(MOTOR_WAIT_TIME);
        steps--;
    }
}
//单步函数
void motor_run()
{
    digitalWrite(PIN_MOTOR_AP, motor_table[motor_pos][0]);
    digitalWrite(PIN_MOTOR_AM, motor_table[motor_pos][1]);
    digitalWrite(PIN_MOTOR_BP, motor_table[motor_pos][2]);
    digitalWrite(PIN_MOTOR_BM, motor_table[motor_pos][3]);

    motor_pos++;

    if(motor_pos >= 8)
    {
        motor_pos = 0;
    }
}
static void init_motor()
{
    pinMode(PIN_MOTOR_AP, OUTPUT);
    pinMode(PIN_MOTOR_AM, OUTPUT);
    pinMode(PIN_MOTOR_BP, OUTPUT);
    pinMode(PIN_MOTOR_BM, OUTPUT);

    digitalWrite(PIN_MOTOR_AP, 0);
    digitalWrite(PIN_MOTOR_AM, 0);
    digitalWrite(PIN_MOTOR_BP, 0);
    digitalWrite(PIN_MOTOR_BM, 0);
}
void em_init_motor(){
    pinMode(PIN_VHEN, OUTPUT);
    digitalWrite(PIN_VHEN, LOW);
    init_motor();
}
