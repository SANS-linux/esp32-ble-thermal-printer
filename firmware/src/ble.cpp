#include <Arduino.h>
#include "config.h"
#include "modules.h"
#include <BLEDevice.h>
#include <BLE2902.h>
#include <atomic>
#include <mutex>
//定义锁
static std::mutex receive_mutex;

static std::atomic<bool> bleConnected{false};

static BLECharacteristic *pCharacteristic;

// 图片接收完成标志
static std::atomic<bool> receive_finished{false};

// 接收异常标志
static std::atomic<bool> receive_error{false};
// 临时存放一行打印数据
static uint8_t line_buffer[PRINT_LINE_BYTES];

// 当前已经接收的字节数量
static uint16_t line_offset = 0;
//重置蓝牙接收状态
bool ble_receive_reset()
{
    //std里面的函数接着类型是std里面的锁接着定义变量lock参数是锁，lock_guard用于在开头自动开锁，末尾自动解锁
    //因为其中带有析构函数（销毁自动触发）和构造函数（创造自动触发），所以需要一个变量来触发，开头触发创造lock上锁，结尾销毁lock解锁
    std::lock_guard<std::mutex> lock(receive_mutex);

    // 清空环形缓冲区
    if(!print_buffer_clear())
    {
        return false;
    }

    // 临时拼包偏移量归零
    line_offset = 0;

    // 清除图片接收完成标志
    receive_finished = false;

    // 清除接收异常标志
    receive_error = false;

    return true;
}

//循环一字节一字节的存，凑够48就发，没凑够就继续，凑不够就暂时不发
static bool receive_print_data(const uint8_t *data,  size_t length)
{

    for(size_t i = 0; i < length; i++)
    {
        // 将收到的数据逐字节放入临时数组
        line_buffer[line_offset] = data[i];

        // 更新偏移量
        line_offset++;

        // 判断是否已经凑够一行
        if(line_offset == PRINT_LINE_BYTES)
        {
            // 写入环形缓冲区
            if(!print_buffer_write(line_buffer))
            {
                Serial.println("打印缓冲区写入失败");

                line_offset = 0;
                return false;
            }

            // 准备接收下一行
            line_offset = 0;
        }
    }

    return true;
}
void ble_report(uint8_t battery,
                uint8_t temp,
                uint8_t paper,
                uint8_t printer){
    if (bleConnected == true){
        uint8_t status[4];
        status[0] = battery;
        status[1] = temp;
        status[2] = paper;
        status[3] = printer;
        //存入数据
        pCharacteristic->setValue(status,sizeof(status));
        //发送手机
        pCharacteristic->notify();
    }
}

//定义一个类继承自带的回调
class bleServerCallbacks : public BLEServerCallbacks
{
    void onConnect(BLEServer *pServer)
    {
        bleConnected = true;
        Serial.println("现在有设备接入~");
    }

    void onDisconnect(BLEServer *pServer)
    {
        bleConnected = false;
        Serial.println("现在有设备断开连接~");
        // 在有设备接入后Advertising广播会被停止，所以要在设备断开连接时重新开启广播
        pServer->startAdvertising();
    }
};

class bleCharacteristicCallbacks : public BLECharacteristicCallbacks
{
    void onRead(BLECharacteristic *pCharacteristic)
    { // 客户端读取事件回调函数
        Serial.println("触发读取事件");
    }

    void onWrite(BLECharacteristic *pCharacteristic)
    { // 客户端写入事件回调函数
        std::lock_guard<std::mutex> lock(receive_mutex);
        size_t length = pCharacteristic->getLength();
        uint8_t *pdata = pCharacteristic->getData();
        if(length == 0 || pdata == nullptr)
        return;

    // 已接收完成或发生错误，等待主循环处理
    if(receive_finished.load() || receive_error.load())
        return;

    // 判断是否为控制命令
    if(length == 5)
    {
        // 一个定义的命令码来的
        if(pdata[0] == 0xA5 &&
           pdata[1] == 0xA5 &&
           pdata[2] == 0xA5 &&
           pdata[3] == 0xA5)
        {
            //第五个字节是具体参数
            Serial.printf("打印浓度等级:%d\n", pdata[4]);

            // 后续在这里添加浓度设置逻辑
            return;
        }

        // 图片接收完成，第五个字节可以是任意
        if(pdata[0] == 0xA6 &&
           pdata[1] == 0xA6 &&
           pdata[2] == 0xA6 &&
           pdata[3] == 0xA6)
        {
            // 检查最后一行是否完整
            if(line_offset != 0)
            {
                Serial.println("图片数据不完整");
                receive_error = true;
                return;
            }

            receive_finished = true;

            Serial.println("图片接收完成");

            return;
        }

    }
                // 普通图片数据，进行拼包
        if(!receive_print_data(pdata, length))
        {
        receive_error = true;
        }
    }
};
bool ble_receive_finished()
{
    return receive_finished.load();
}

bool ble_receive_error()
{
    return receive_error.load();
}
void init_ble()
{
    //直接调用自带的类里面的初始化
    BLEDevice::init(BLE_NAME); // 填写自身对外显示的蓝牙设备名称，并初始化蓝牙功能

    BLEServer *pServer = BLEDevice::createServer();  // 创建服务器，板卡与手机的关系：手机是客户端，板卡蓝牙是服务器
    pServer->setCallbacks(new bleServerCallbacks()); // 绑定回调函数

    BLEService *pService = pServer->createService(SERVICE_UUID); // 创建服务
    pCharacteristic = pService->createCharacteristic(            // 创建特征
        CHARACTERISTIC_UUID,
        BLECharacteristic::PROPERTY_READ |
            BLECharacteristic::PROPERTY_NOTIFY |
            BLECharacteristic::PROPERTY_WRITE);
    pCharacteristic->setCallbacks(new bleCharacteristicCallbacks());// 绑定回调函数
    pCharacteristic->addDescriptor(new BLE2902());
    pService->start(); // 启动服务
    BLEDevice::startAdvertising();// 开启Advertising广播
}
