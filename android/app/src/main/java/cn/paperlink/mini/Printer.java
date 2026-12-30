package cn.paperlink.mini;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.os.*;
import android.annotation.SuppressLint;
import java.util.*;

@SuppressLint("MissingPermission")
final class Printer {
    interface View {
        void log(String s);
        void refresh();
        void found(BluetoothDevice d,String name);
    }
    private final Context ctx;
    private final View ui;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final SharedPreferences pref;
    private BluetoothGatt link;
    private BluetoothGattCharacteristic out;
    private BluetoothLeScanner scanner;
    private ScanCallback scan;
    private Runnable timeout;
    private int mtu=23, offset, sent, phase;
    private long stamp, finishAt, started;
    private int packets;
    boolean fast=true;
    private boolean jobFast;
    private void priority(boolean active){
        if(link==null||!jobFast)return;
        try {link.requestConnectionPriority(active?BluetoothGatt.CONNECTION_PRIORITY_HIGH:BluetoothGatt.CONNECTION_PRIORITY_BALANCED);}
        catch(Exception ignored){}
    }
    private byte[] data;
    private boolean sawBusy;
    String info="请先连接 Mini-Printer";
    int bat=-1,temp=-1,paper=-1,state=-1;
    boolean online=false, waiting=false;
    Printer(Context ctx,View ui){
        this.ctx=ctx;this.ui=ui;pref=ctx.getSharedPreferences("printer",0);
    }
    long now(){return SystemClock.elapsedRealtime();}
    boolean connected(){return link!=null;}
    boolean dirty(){return pref.getBoolean("unfinished",false);}
    void cleared(){pref.edit().putBoolean("unfinished",false).commit(); note("已确认打印机重启，请重新连接");}
    boolean sending(){return data!=null;}
    boolean fresh(){return stamp>0 && now()-stamp<4000;}
    boolean ready(){return online && fresh() && !waiting && !dirty() && !sending() &&
            Protocol.ready(paper,state,temp,now()-stamp);}
    void note(String msg){info=msg;ui.log(msg);ui.refresh();}
    void cancelTimer(){if(timeout!=null)h.removeCallbacks(timeout);timeout=null;}
    void guard(String what,int ms){
        cancelTimer();timeout=()->close(what+"超时");h.postDelayed(timeout,ms);
    }
    void stopScan(){
        ScanCallback old=scan;scan=null;
        try{if(scanner!=null&&old!=null)scanner.stopScan(old);}catch(Exception ignored){}
    }
    void search(BluetoothAdapter a){
        stopScan();
        try{
            for(BluetoothDevice d:a.getBondedDevices())
                if("Mini-Printer".equalsIgnoreCase(d.getName()))ui.found(d,"已保存");
            scanner=a.getBluetoothLeScanner();
            if(scanner==null){note("无法启动扫描，检查手机蓝牙");return;}
            final Set<String> seen=new HashSet<>();
            ScanCallback cb=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult r){
                    if(scan!=this)return;
                    try{
                        BluetoothDevice dev=r.getDevice();seen.add(dev.getAddress());
                        String n=r.getScanRecord()==null?null:r.getScanRecord().getDeviceName();
                        if("Mini-Printer".equalsIgnoreCase(n)||"Mini-Printer".equalsIgnoreCase(dev.getName())){
                            ui.found(dev,r.getRssi()+" dBm");
                        }
                    }catch(SecurityException e){stopScan();note("缺少附近设备权限");}
                }
                @Override public void onScanFailed(int code){
                    if(scan==this){stopScan();note("扫描失败，系统错误码 "+code+"，稍后重试");}
                }
            };
            scan=cb;
            scanner.startScan(null,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),cb);
            note("正在扫描，等待 10 秒…");
            h.postDelayed(()->{if(scan==cb){stopScan();note("扫描结束 · 发现 "+seen.size()+" 台蓝牙设备");}},10000);
        }catch(Exception e){stopScan();note("扫描错误 "+e.getClass().getSimpleName());}
    }
    void connect(BluetoothDevice d){
        stopScan();if(link!=null)close("切换设备");
        mtu=23;phase=1;
        try{
            note("正在连接 Mini-Printer…");
            link=d.connectGatt(ctx,false,cb,BluetoothDevice.TRANSPORT_LE);
            if(link==null){close("系统未创建连接");return;}
            guard("连接",15000);ui.refresh();
        }catch(Exception e){close("连接失败 "+e.getClass().getSimpleName());}
    }
    void close(String msg){
        stopScan();cancelTimer();if(sending())priority(false);BluetoothGatt g=link;link=null;out=null;phase=0;
        online=false;waiting=false;stamp=0;data=null;bat=temp=paper=state=-1;
        if(g!=null){try{g.disconnect();}catch(Exception ignored){}try{g.close();}catch(Exception ignored){}}
        note(msg+(dirty()?" · 有未确认任务，请先重启打印机":""));
    }
    void run(BluetoothGatt g,Runnable job){
        h.post(()->{if(link!=g)return;try{job.run();}catch(Exception e){close("蓝牙错误 "+e.getClass().getSimpleName());}});
    }
    private void discover(){
        if(phase!=2)return;
        phase=3;guard("查找服务",10000);note("正在核对打印服务…");
        if(!link.discoverServices())close("无法查找服务");
    }
    private void subscribe(){
        phase=4;
        BluetoothGattService service=link.getService(Protocol.SERVICE);
        out=service==null?null:service.getCharacteristic(Protocol.CHAR);
        if(out==null){close("找不到 demo1 打印服务或特征");return;}
        int flags=out.getProperties();
        if((flags&BluetoothGattCharacteristic.PROPERTY_WRITE)==0){close("设备不支持有响应写入");return;}
        BluetoothGattDescriptor d=out.getDescriptor(Protocol.CCCD);
        if(d==null||!link.setCharacteristicNotification(out,true)){close("无法订阅打印状态");return;}
        guard("订阅状态",8000);
        byte[] on=BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
        boolean ok;
        if(Build.VERSION.SDK_INT>=33)ok=link.writeDescriptor(d,on)==0;
        else {d.setValue(on);ok=link.writeDescriptor(d);}
        if(!ok)close("系统拒绝订阅");
    }
    private final BluetoothGattCallback cb=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int code,int s){
            run(g,()->{
                if(code!=0||s==BluetoothProfile.STATE_DISCONNECTED){close("连接断开，GATT "+code);return;}
                if(s!=BluetoothProfile.STATE_CONNECTED||phase!=1)return;
                phase=2;guard("协商 MTU",8000);
                note("已连接 · 正在协商 MTU");
                if(!g.requestMtu(185))discover();
            });
        }
        @Override public void onMtuChanged(BluetoothGatt g,int value,int code){
            run(g,()->{if(code==0)mtu=Math.max(23,value);ui.log("MTU "+mtu);discover();});
        }
        @Override public void onServicesDiscovered(BluetoothGatt g,int code){
            run(g,()->{if(phase!=3)return;if(code!=0)close("发现服务失败 "+code);else subscribe();});
        }
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int code){
            run(g,()->{if(phase!=4)return;if(code!=0){close("订阅失败 "+code);return;}
                phase=5;online=true;cancelTimer();note("已订阅 · 等待电量、温度和纸张状态");
                guard("等待状态通知",9000);});
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] v){
            if(Protocol.CHAR.equals(c.getUuid()))run(g,()->status(v));
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){
            byte[] v=c.getValue();if(v!=null)onCharacteristicChanged(g,c,v.clone());
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int code){
            run(g,()->{if(!sending()||!Protocol.CHAR.equals(c.getUuid()))return;
                if(code!=0){close("写入失败 GATT "+code+"，已确认 "+offset+" 字节");return;}
                cancelTimer();
                if(sent==0){
                    priority(false);
                    ui.log("传输 "+(now()-started)+" ms · 图片写入 "+packets+" 次 · 结束指令 1 次");
                    data=null;waiting=true;sawBusy=false;finishAt=now();
                    note("A6 已写入 · 等待打印机状态");
                    h.postDelayed(()->{if(waiting && now()-finishAt>=29900)close("未收到完成状态，先检查出纸");},30000);
                    return;
                }
                int prev=offset;offset+=sent;packets++;
                if(prev/480!=offset/480||offset==data.length||packets==1){
                    info="已写入 "+(offset/48)+" / "+data.length/48+" 行";
                    ui.refresh();
                }
                if(prev/4800!=offset/4800||offset==data.length)ui.log("已确认 "+offset+" 字节");
                next();
            });
        }
    };
    private void status(byte[] v){
        if(v==null||(v.length!=4&&v.length!=7)||phase<5)return;
        if(v.length==7&&v[3]!=4)return;
        int before=state;
        bat=v[0]&255;temp=v[1]&255;paper=v[2]&255;state=v[3]&255;stamp=now();
        if(phase==5){phase=6;cancelTimer();note("状态已同步 · MTU "+mtu);}
        if(before!=state||waiting)ui.log("状态 "+state+"，纸张 "+paper+"，温度 "+temp+"°C");
        if(state==4){
            if(before!=4||sending()||waiting){
                boolean interrupted=sending();
                if(interrupted){priority(false);data=null;cancelTimer();}
                String when=interrupted?"发送中":waiting?(sawBusy?"打印中":"已写入 A6，未观察到打印态"):"连接时";
                waiting=false;
                note(when+" · 状态 4 · "+Protocol.cause(v)+"。检查纸张和温度，正常后长按机身键 1–2 秒再松开。");
            }
            return;
        }
        if(before==4 && state==0 && paper==0 && temp<65){
            pref.edit().putBoolean("unfinished",false).commit();
            note("已观察到设备由异常恢复为空闲，请重新确认任务");
        }
        if((sending()||waiting)&&(paper!=0||temp>=65)){
            close("设备上报 "+Protocol.cause(v)+" · 纸张 "+paper+"，温度 "+temp);return;
        }
        if(waiting){
            if(state==2){sawBusy=true;info="打印机正在工作…";}
            if(state==0&&(sawBusy||now()-finishAt>=3500)){
                waiting=false;pref.edit().putBoolean("unfinished",false).commit();
                note(sawBusy?"打印机已从打印返回空闲":"已发送，设备空闲 · 请检查纸面");
            }
        }
        ui.refresh();
    }
    void print(byte[] job){
        if(!ready()||job.length==0||job.length%48!=0||job.length>48000){note("状态或数据已变化，请检查后重试");return;}
        if(!pref.edit().putBoolean("unfinished",true).commit()){note("无法保存任务标记");return;}
        data=job;offset=0;packets=0;started=now();jobFast=fast;
        priority(true);
        note("开始发送 "+job.length/48+" 行 · 每包最多 "+Protocol.chunk(mtu,jobFast)+" 字节");
        next();
    }
    private void next(){
        try{
            if(!fresh()){close("设备状态过期，传输已中止");return;}
            byte[] packet;
            if(offset==data.length){
                packet=Protocol.END.clone();sent=0;ui.log("发送结束指令 A6 A6 A6 A6 01");
            }else{
                packet=Protocol.packet(data,offset,mtu,jobFast);sent=packet.length;
            }
            guard("写入 "+offset+" 字节处",6000);
            int mode=BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            boolean ok;
            if(Build.VERSION.SDK_INT>=33)ok=link.writeCharacteristic(out,packet,mode)==0;
            else{out.setWriteType(mode);out.setValue(packet);ok=link.writeCharacteristic(out);}
            if(!ok)close("系统未接受写入，偏移 "+offset);
        }catch(Exception e){close("写入异常 "+e.getClass().getSimpleName());}
    }
}
