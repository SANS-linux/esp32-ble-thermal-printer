package cn.paperlink.mini;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Desktop-only test chart. Draw synthetic inputs and plot Raster output at integer zoom. */
public class ClaritySample {
    static final Color ink=new Color(0x142f32),green=new Color(0x006c5d),muted=new Color(0x506764);
    static final String family="Microsoft YaHei";
    static void label(Graphics2D g,String s,int x,int y,int size,Color c){
        g.setColor(c);g.setFont(new Font(family,Font.PLAIN,size));g.drawString(s,x,y);
    }
    static Raster fixture(int type){
        int w=1152,h=type==0?216:type==1?90:240;
        BufferedImage src=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=src.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,w,h);g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if(type==0){
            label(g,"纸印  /  Mini Printer    ESP32    384 × 960",36,79,51,Color.BLACK);
            label(g,"细节测试   小字与轮廓    Aa Bb Cc    0123456789",36,164,44,new Color(0x3c3c3c));
        }else if(type==1){
            for(int x=0;x<w;x+=24){g.fillRect(x,0,1,h);g.fillRect(x+12,0,2,h);}
        }else{
            for(int x=0;x<w;x++){
                int v=8+8*(x/144);
                g.setColor(new Color(v,v,v));g.drawLine(x,0,x,h-1);
            }
            for(int i=0;i<8;i++)label(g,String.format("%02d",(i+1)*8),i*144+39,144,54,new Color(0x888888));
        }
        g.dispose();
        return new Raster(new Raster.Source(src.getRGB(0,0,w,h,null,0,w),w,h),0,false);
    }
    static void plot(Graphics2D g,Raster r,int x,int y,int type,int strength){
        int[] out=new int[r.height*384];
        r.render(type==2?Raster.ART:Raster.TEXT,type==2?140:160,false,strength,out);
        BufferedImage bits=new BufferedImage(384,r.height,BufferedImage.TYPE_INT_RGB);
        bits.setRGB(0,0,384,r.height,out,0,384);
        g.drawImage(bits,x,y,768,2*r.height,null);
    }
    public static void main(String[] args)throws Exception{
        BufferedImage sheet=new BufferedImage(1664,878,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setColor(new Color(0xeff5f2));g.fillRect(0,0,1664,878);
        label(g,"纸印 BLE 1.3    /    清晰度对比",48,74,43,ink);
        label(g,"合成测试图   ·   384 点宽   ·   放大 2 倍显示",1064,72,26,muted);
        label(g,"关闭增强",48,154,34,muted);label(g,"开启增强",848,154,34,green);
        String[] labels={"文字模式   /   阈值 160，清晰度 0 与 55","细线测试   /   96 条竖线交替使用 1 和 2 像素宽度，等比缩小至三分之一","动漫模式   /   8 级暗色背景，清晰度 0 与 60"};
        int[] ys={224,448,612};
        for(int k=0;k<3;k++){
            int y=ys[k];label(g,labels[k],48,y-20,25,ink);
            Raster r=fixture(k);
            plot(g,r,48,y,k,0);plot(g,r,848,y,k,k==2?60:55);
        }
        label(g,"两列使用相同输入，直接显示应用生成的黑白点阵。实际纸面效果还受纸张和打印头影响。",48,837,25,muted);
        g.dispose();ImageIO.write(sheet,"png",new File(args[0]));
    }
}
