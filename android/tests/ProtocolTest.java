package cn.paperlink.mini;
import java.util.*;
import java.io.ByteArrayOutputStream;

public final class ProtocolTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        int[] row=new int[384];Arrays.fill(row,0xffffffff);
        row[0]=row[7]=row[8]=row[383]=0xff000000;
        byte[] b=Protocol.encode(row);
        check(b.length==41*48&&b[0]==(byte)129&&b[1]==(byte)128&&b[47]==1);
        for(int i=48;i<b.length;i++) check(b[i]==0);
        int[] full=new int[960*384];Arrays.fill(full,0xff000000);
        check(Protocol.encode(full).length==48000);
        boolean rejected=false;
        try{Protocol.encode(new int[961*384]);}catch(IllegalArgumentException e){rejected=true;}
        check(rejected);
        rejected=false;
        Arrays.fill(row,0xffffffff);
        try{Protocol.encode(row);}catch(IllegalArgumentException e){rejected=true;}
        check(rejected);
        check(Protocol.ready(0,0,21,900)&&!Protocol.ready(0,0,65,100)&&!Protocol.ready(1,0,21,10)&&!Protocol.ready(0,2,21,100)&&!Protocol.ready(0,0,21,4000));
        check(Arrays.equals(Protocol.END,new byte[]{-90,-90,-90,-90,1}));
        byte[] random=new byte[48000];new Random(22).nextBytes(random);
        check(Protocol.cause(new byte[]{96,23,0,4,1,(byte)155,1}).contains("411"));
        check(Protocol.cause(new byte[]{90,21,0,4}).contains("未提供"));
        for(int h:new int[]{200,411,1000}) for(boolean fast:new boolean[]{false,true})for(int mtu=23;mtu<=517;mtu++){
            random=Arrays.copyOf(random,h*48);new Random(h).nextBytes(random);int packets=0;
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            int lines=0,offset=0;
            while(out.size()<random.length){
                byte[] packet=Protocol.packet(random,out.size(),mtu,fast);packets++;
                check(packet.length!=5&&packet.length<=mtu-3&&packet.length>0);
                for(byte x:packet){
                    out.write(x);if(++offset==48){lines++;offset=0;}
                }
            }
            if(mtu==517&&h==411){check(packets==(fast?83:411));System.out.println("411 rows @517 fast="+fast+" packets="+packets);}
            check(lines==h&&offset==0&&Arrays.equals(random,out.toByteArray()));
        }
        System.out.println("PASS: MSB, 40 blank lines, job limits, status, A6, 200/411/1000 row roundtrips, two modes for all 495 MTUs");
    }
}
