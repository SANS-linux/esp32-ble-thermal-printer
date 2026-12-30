#include <Arduino.h>
#include "config.h"
#include "modules.h"
#include <atomic>
#include <freertos/FreeRTOS.h>
#include <freertos/semphr.h>

// 打印数据缓冲区
static uint8_t print_buffer[PRINT_MAX_LINES][PRINT_LINE_BYTES];

// 写入位置
static uint16_t write_index = 0;

// 读取位置
static uint16_t read_index = 0;

// 当前缓存行数
static uint16_t line_count = 0;

// 互斥锁
static SemaphoreHandle_t buffer_mutex = nullptr;

bool print_buffer_init()
{
    buffer_mutex = xSemaphoreCreateMutex();

    if(buffer_mutex == nullptr)
    {
        Serial.println("Mutex create failed");
        return false;
    }

    write_index = 0;
    read_index = 0;
    line_count = 0;

    return true;
}
bool print_buffer_write(const uint8_t *data)
{
    if(data == nullptr || buffer_mutex == nullptr)
        return false;

    // 获取互斥锁，pdture是这个的xSemaphoreTake的返回值
    if(xSemaphoreTake(buffer_mutex, pdMS_TO_TICKS(10)) != pdTRUE)
        return false;

    // 判断缓冲区是否已满
    if(line_count >= PRINT_MAX_LINES)
    {
        xSemaphoreGive(buffer_mutex);
        return false;
    }

    // 拷贝一行数据
    memcpy(print_buffer[write_index], data, PRINT_LINE_BYTES);

    // 更新写入位置
    write_index++;

    // 到达末尾后重新回到开头
    if(write_index >= PRINT_MAX_LINES)
    {
        write_index = 0;
    }

    // 缓存行数增加
    line_count++;

    // 释放互斥锁
    xSemaphoreGive(buffer_mutex);

    return true;
}
bool print_buffer_read(uint8_t *data)
{
    if(data == nullptr || buffer_mutex == nullptr)
        return false;

    // 获取互斥锁
    if(xSemaphoreTake(buffer_mutex, pdMS_TO_TICKS(10)) != pdTRUE)
        return false;

    // 判断缓冲区是否为空
    if(line_count == 0)
    {
        xSemaphoreGive(buffer_mutex);
        return false;
    }

    // 取出一行数据
    memcpy(data, print_buffer[read_index],PRINT_LINE_BYTES);

    // 更新读取位置
    read_index++;

    if(read_index >= PRINT_MAX_LINES)
    {
        read_index = 0;
    }

    // 剩余行数减少
    line_count--;

    // 释放互斥锁
    xSemaphoreGive(buffer_mutex);

    return true;
}
bool print_buffer_get_count(uint16_t &count)
{
    if(buffer_mutex == nullptr)
        return false;

    if(xSemaphoreTake(buffer_mutex,
                     pdMS_TO_TICKS(10)) != pdTRUE)
        return false;

    count = line_count;

    xSemaphoreGive(buffer_mutex);

    return true;
}
bool print_buffer_clear()
{
    if(buffer_mutex == nullptr)
        return false;

    if(xSemaphoreTake(buffer_mutex,
                     pdMS_TO_TICKS(10)) != pdTRUE)
        return false;

    write_index = 0;
    read_index = 0;
    line_count = 0;

    xSemaphoreGive(buffer_mutex);

    return true;
}
