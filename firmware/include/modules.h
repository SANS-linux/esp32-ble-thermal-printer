#pragma once
#include <stdint.h>
//led
typedef enum
{
  LED_OFF = 0,
  LED_ON,
  LED_LOW_FLASH,
  LED_QUICK_FLASH,
} LED_STATUS;

void em_led_flash(int ms);
void em_led_set_status(LED_STATUS status);
void em_led_init();

//buttom

void key_check_run();
void em_button_init();
bool get_button_long_press();

//battery
uint8_t read_battery();

//ble
void init_ble();
bool ble_receive_finished();
bool ble_receive_error();
void ble_report(uint8_t battery,
                uint8_t temp,
                uint8_t paper,
                uint8_t printer);
bool ble_receive_reset();
//paper
typedef enum{
    PAPER_STATUS_NORMAL = 0,
    PAPER_STATUS_LACK,
}paper_state_e;
void em_paper_init();
paper_state_e read_paper_status();
paper_state_e get_paper_status();

//temperature
float get_adc_temperature();
void em_temperature_init();

//motor
void motor_start();
void motor_stop();
void motor_run_step(uint32_t steps);
void em_init_motor();
void motor_run();

// printer
void init_printer();
void testSTB();
//打印时初始化
void init_printing();
bool printer_process_line();
void printer_stop();

//buffer
bool print_buffer_init();
bool print_buffer_write(const uint8_t *data);
bool print_buffer_read(uint8_t *data);
bool print_buffer_get_count(uint16_t &count);
bool print_buffer_clear();
