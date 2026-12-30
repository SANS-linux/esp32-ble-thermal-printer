package cn.paperlink.mini;

import java.util.Arrays;

/** 仅处理像素。每次从同一份灰度底图旋转、缩放，再按模式生成一位图。 */
final class Raster {
    static final int TEXT=0, PHOTO=1, ART=2, EDGE=3;
    static final int BLACK=0xff000000, WHITE=0xffffffff;
    static final int W=Protocol.WIDTH, MAX_H=Protocol.LIMIT-Protocol.TAIL;
    static final int[] DEFAULTS={160,140,140,140}; // 40..240，抖动模式 140 为中性

    static final class Source {
        final int w,h;
        final byte[] gray;
        Source(int[] argb,int w,int h){
            if(w<=0||h<=0||argb.length!=w*h)throw new IllegalArgumentException();
            this.w=w;this.h=h;gray=new byte[argb.length];
            for(int i=0;i<gray.length;i++){
                int p=argb[i], alpha=p>>>24;
                gray[i]=(byte)(255-((255-Protocol.gray(p))*alpha+127)/255);
            }
        }
        Region full(int turns){
            return (turns&1)==0?new Region(0,0,w,h):new Region(0,0,h,w);
        }
        int index(int x,int y,int turns){
            switch(turns&3){
                case 1:return (h-1-x)*w+y;
                case 2:return gray.length-1-(y*w+x);
                case 3:return x*w+w-1-y;
                default:return y*w+x;
            }
        }
    }
    // 区域使用当前朝向下的底图坐标。显示框与打印分辨率不影响裁剪精度。
    static final class Region {
        final int x,y,w,h;
        Region(int x,int y,int w,int h){
            if(x<0||y<0||w<1||h<1)throw new IllegalArgumentException();
            this.x=x;this.y=y;this.w=w;this.h=h;
        }
        Region clockwise(int oldHeight){return new Region(oldHeight-y-h,x,h,w);}
    }

    final int width,height,left;
    final byte[] gray;
    private final int[] work;
    private final int stride;
    private byte[] boost,adjusted;

    Raster(Source src,int turns,boolean small){
        this(src,turns,small,src.full(turns));
    }
    Raster(Source src,int turns,boolean small,Region crop){
        turns &= 3;
        Region full=src.full(turns);
        if(crop.x>full.w-crop.w||crop.y>full.h-crop.h)throw new IllegalArgumentException();
        int sw=crop.w,sh=crop.h;
        double scale=Math.min((double)W/sw,(small?160.0:MAX_H)/sh);
        width=Math.max(1,(int)Math.round(sw*scale));
        height=Math.max(1,(int)Math.round(sh*scale));
        left=(W-width)/2;
        stride=width+4;
        work=new int[stride*3];
        gray=new byte[width*height];
        // 以旋转后的左上角为原点，用两个步长访问原图，不反复缩放上一次预览。
        int base=src.index(crop.x,crop.y,turns);
        int dx=src.index(crop.x+1,crop.y,turns)-base;
        int dy=src.index(crop.x,crop.y+1,turns)-base;
        // 按覆盖面积加权，减轻小字和细线在缩图时被直接跳过的问题。
        int area=sw*sh;
        for(int y=0;y<height;y++){
            int t=y*sh,b=t+sh;
            for(int x=0;x<width;x++){
                int l=x*sw,r=l+sw;
                long sum=0;
                for(int sy=t/height;sy*height<b;sy++){
                    int wy=Math.min(b,(sy+1)*height)-Math.max(t,sy*height);
                    for(int sx=l/width;sx*width<r;sx++){
                        int wx=Math.min(r,(sx+1)*width)-Math.max(l,sx*width);
                        sum+=(long)(src.gray[base+sx*dx+sy*dy]&255)*wx*wy;
                    }
                }
                gray[y*width+x]=(byte)((sum+area/2)/area);
            }
        }
    }

    void render(int mode,int level,boolean invert,int[] out){
        render(mode,level,invert,0,out);
    }

    // 积分图仅在首次启用增强时生成。移动滑块复用两种尺度的细节。
    private int mean(int[] sum,int x,int y,int radius){
        int l=Math.max(0,x-radius),r=Math.min(width,x+radius+1);
        int t=Math.max(0,y-radius),b=Math.min(height,y+radius+1);
        int n=(r-l)*(b-t),s=width+1;
        return (sum[b*s+r]-sum[b*s+l]-sum[t*s+r]+sum[t*s+l]+n/2)/n;
    }
    private static int suppressNoise(int v,int floor){
        return Integer.signum(v)*Math.max(0,Math.abs(v)-floor);
    }
    private void prepare(){
        int[] sum=new int[(width+1)*(height+1)];
        for(int y=0;y<height;y++){
            int line=0;
            for(int x=0;x<width;x++){
                line+=gray[y*width+x]&255;
                int j=y*(width+1)+x+1;
                sum[j+width+1]=sum[j]+line;
            }
        }
        boost=new byte[gray.length];adjusted=new byte[gray.length];
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            int i=y*width+x,v=gray[i]&255;
            int near=mean(sum,x,y,1),wide=mean(sum,x,y,5);
            int fine=suppressNoise(v-near,3),local=suppressNoise(near-wide,5);
            // 细笔画增强多一些，较宽的明暗变化增强少一些，避免产生大块光晕。
            int delta=fine*3/2+local/3;
            boost[i]=(byte)Math.max(-78,Math.min(78,delta));
        }
    }
    private byte[] enhance(int mode,int strength){
        if(strength==0)return gray;
        if(boost==null)prepare();
        for(int i=0;i<gray.length;i++){
            int v=gray[i]&255;
            int delta=boost[i];
            if(mode==PHOTO||mode==ART){
                // 压缩靠近全黑和全白的色阶，给阴影和高光多留一些网点。
                int t=Math.min(v,255-v);
                int lift=Math.min(t*2,Math.max(0,100-t)/2);
                if(mode==PHOTO)lift/=2;
                delta+=(v<128?lift:-lift);
            }
            adjusted[i]=(byte)Math.max(0,Math.min(255,v+delta*strength/100));
        }
        return adjusted;
    }
    void render(int mode,int level,boolean invert,int strength,int[] out){
        if(out.length!=height*W||mode<0||mode>3||level<40||level>240||strength<0||strength>100)throw new IllegalArgumentException();
        byte[] tones=enhance(mode,strength);
        Arrays.fill(out,WHITE);
        Arrays.fill(work,0);
        // 左右各预留两格，边缘扩散误差落在保护区，不跨行串到另一侧。
        for(int y=0;y<height;y++){
            int a=y%3*stride,b=(y+1)%3*stride,c=(y+2)%3*stride;
            int d=(y&1)==0?1:-1;
            for(int x=d>0?0:width-1;x>=0&&x<width;x+=d){
                int i=y*width+x,p=y*W+left+x;
                if(mode==EDGE){
                    if(sobel(tones,x,y)>=(260-level)*2)out[p]=BLACK;
                    continue;
                }
                int v=tones[i]&255;
                if(invert)v=255-v;
                if(mode==TEXT){
                    if(v<level)out[p]=BLACK;
                    continue;
                }
                // 明暗曲线只调整中间调，黑白端点保持纯色。
                v+=(140-level)*v*(255-v)/26010;
                int k=x+2;
                // 误差用 1/16 灰度作单位，蛇形扫描可减少单向纹路。
                int value=v*16+work[a+k];
                boolean ink=value<128*16;
                if(ink)out[p]=BLACK;
                int err=value-(ink?0:255*16);
                if(mode==PHOTO){
                    int e=Math.round(err/16f);
                    work[a+k+d]+=7*e;
                    work[b+k-d]+=3*e;
                    work[b+k]+=5*e;
                    work[b+k+d]+=e;
                }else{
                    int e=Math.round(err/8f);
                    work[a+k+d]+=e;
                    work[a+k+2*d]+=e;
                    work[b+k-d]+=e;
                    work[b+k]+=e;
                    work[b+k+d]+=e;
                    work[c+k]+=e;
                }
            }
            Arrays.fill(work,a,a+stride,0);
        }
    }

    private int sobel(byte[] gray,int x,int y){
        int l=Math.max(0,x-1),r=Math.min(width-1,x+1);
        int t=Math.max(0,y-1)*width,m=y*width,b=Math.min(height-1,y+1)*width;
        int tl=gray[t+l]&255,tr=gray[t+r]&255,bl=gray[b+l]&255,br=gray[b+r]&255;
        int gx=tr+br-tl-bl+2*((gray[m+r]&255)-(gray[m+l]&255));
        int gy=bl+br-tl-tr+2*((gray[b+x]&255)-(gray[t+x]&255));
        return Math.abs(gx)+Math.abs(gy);
    }
}
