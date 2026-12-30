package cn.paperlink.mini;

import java.util.Arrays;
import java.util.UUID;

/** 与 demo1/config.h 和 ble.cpp 对应。所有图片统一为 384 点宽。 */
final class Protocol {
    static final UUID SERVICE=UUID.fromString("4fafc201-1fb5-459e-8fcc-c5c9c331914b");
    static final UUID CHAR=UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8");
    static final UUID CCCD=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    static final int WIDTH=384, ROW=48, LIMIT=1000, TAIL=40;
    static final byte[] END={(byte)166,(byte)166,(byte)166,(byte)166,1};
    static int gray(int p){return (((p>>16)&255)*299+((p>>8)&255)*587+(p&255)*114+500)/1000;}
    // 输入是预览中的最终黑白点阵，避免发送时重复做图像处理。
    static byte[] encode(int[] pixels){
        int h=pixels.length/WIDTH;
        if(h<1 || h+TAIL>LIMIT || h*WIDTH!=pixels.length) throw new IllegalArgumentException("尺寸不符合要求");
        byte[] out=new byte[(h+TAIL)*ROW];
        boolean ink=false;
        for(int i=0;i<pixels.length;i++) if(pixels[i]==0xff000000){
            out[i>>>3]|=(byte)(128 >>> (i&7)); ink=true;
        }
        if(!ink)throw new IllegalArgumentException("预览是空白的，请先添加内容或调整阈值。");
        return out;
    }
    // 有响应写入。优先整行合并，最多 240 字节，兼容模式仍按 1.0 的每行限制。
    static int chunk(int mtu,boolean fast){
        if(mtu<23)throw new IllegalArgumentException();
        int capacity=Math.min(mtu-3,fast?240:48);
        return capacity>=48?capacity/ROW*ROW:capacity;
    }
    static byte[] packet(byte[] image,int offset,int mtu,boolean fast){
        if(image.length%ROW!=0||offset<0||offset>=image.length)throw new IllegalArgumentException();
        int left=fast?image.length-offset:ROW-offset%ROW;
        int n=Math.min(chunk(mtu,fast),left);
        if(left-n==5)n--;
        return Arrays.copyOfRange(image,offset,offset+n);
    }
    static String cause(byte[] v){
        if(v==null||v.length<4)return "状态包不完整";
        int code=v.length==7?(v[4]&255):0;
        String[] names={"固件未提供具体原因","末行不足 48 字节","写入缓冲区失败","收到结束指令时无完整行",
                "启动时检测到缺纸","启动时温度采样无效或超限","打印中纸张检测触发","打印中温度采样无效或超限",
                "读取行数失败","任务结束后缓冲复位失败","读取打印行失败","接收事件异常"};
        String why=(v[3]&255)==4 ? (code<names.length?names[code]:"未知错误") :
                (v[2]!=0?"缺纸":"温度异常");
        if(v.length==7)why="E"+code+" "+why+" · 已入队 "+((v[5]&255)+256*(v[6]&255))+" 行";
        return why;
    }
    static boolean ready(int paper,int state,int temp,long age){
        return paper==0 && state==0 && temp>=0 && temp<65 && age>=0 && age<4000;
    }
}
