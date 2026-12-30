package cn.paperlink.mini;

import java.util.Arrays;
import java.util.Random;
import static cn.paperlink.mini.Raster.*;

public final class RasterTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static int gray(int v){return BLACK|v*0x10101;}
    static int[] draw(Raster r,int mode,int level,boolean inv){
        int[] out=new int[W*r.height];
        r.render(mode,level,inv,out);
        return out;
    }
    static int count(int[] a){
        int n=0;
        for(int v:a){if(v==BLACK)n++;else check(v==WHITE,"non-binary preview");}
        return n;
    }
    static void verifyJob(int[] a){
        byte[] job=Protocol.encode(a);
        check(job.length==a.length/8+40*48,"size");
        for(int i=0;i<a.length;i++)
            check(((job[i/8]&(128>>(i%8)))!=0)==(a[i]==BLACK),"dot differs from preview");
        for(int i=a.length/8;i<job.length;i++)check(job[i]==0,"tail");
    }
    static void checkClarity(){
        int[] bars=new int[W*3*3*60];
        Arrays.fill(bars,WHITE);
        for(int y=0;y<180;y++)for(int x=0;x<384;x+=8){
            bars[y*W*3+x*3]=BLACK;
            bars[y*W*3+(x+4)*3]=BLACK;
            bars[y*W*3+(x+4)*3+1]=BLACK;
        }
        Source image=new Source(bars,1152,180);
        Raster fine=new Raster(image,0,false);
        int[] before=draw(fine,TEXT,160,false),after=new int[before.length];
        fine.render(TEXT,160,false,55,after);
        check(count(before)==48*60&&count(after)==96*60,"thin stroke recovery");
        for(int i=0;i<after.length;i++)check((after[i]==BLACK)==(i%4==0),"stroke location");
        verifyJob(after);
        System.out.println("1px and 2px lines at 3:1 reduction, text cutoff 160: "+count(before)/60+" -> "+count(after)/60+" out of 96");
        int[] dark=new int[W*64];Arrays.fill(dark,gray(24));
        Raster shade=new Raster(new Source(dark,W,64),0,false);
        int[] boosted=new int[dark.length];shade.render(ART,140,false,60,boosted);
        int whiteBefore=dark.length-count(draw(shade,ART,140,false));
        int whiteAfter=dark.length-count(boosted);
        check(whiteAfter>whiteBefore,"shadow tone separation");
        System.out.println("white dots on gray 24, art: "+whiteBefore+" -> "+whiteAfter+" out of "+dark.length);
        Arrays.fill(dark,WHITE);
        for(int i=0;i<dark.length;i+=2)dark[i]=BLACK;
        Raster stripe=new Raster(new Source(dark,W,64),0,false);
        for(int mode=0;mode<=ART;mode++){
            stripe.render(mode,140,false,100,boosted);
            check(Arrays.equals(dark,boosted),"pure lines unchanged");
        }
        int[] all=new int[778*450];Random random=new Random(13);
        for(int i=0;i<all.length;i++)all[i]=BLACK|random.nextInt(1<<24);
        Source src=new Source(all,778,450);
        Region box=new Region(143,79,384,315);
        int[] selected=new int[384*315];
        for(int i=0;i<315;i++)System.arraycopy(all,(i+79)*778+143,selected,384*i,384);
        Source target=new Source(selected,384,315);
        for(int t=0;t<4;t++){
            Raster cropped=new Raster(src,t,false,box);
            check(Arrays.equals(cropped.gray,new Raster(target,t,false).gray),"crop orientation");
            for(int mode=0;mode<4;mode++)for(boolean invert:new boolean[]{true,false}){
                int[] off=draw(cropped,mode,140,invert);
                int[] on=new int[off.length];
                for(int n:new int[]{45,100,0}){
                    cropped.render(mode,140,invert,n,on);
                    verifyJob(on);
                    if(n==0)check(Arrays.equals(off,on),"zero restores processing");
                }
            }
            box=box.clockwise(src.full(t).h);
        }
        check(box.x==143&&box.y==79&&box.w==384&&box.h==315,"four rotations");
        boolean caught=false;
        try{new Raster(src,0,false,new Region(777,448,2,2));}catch(IllegalArgumentException e){caught=true;}
        check(caught,"invalid crop");
        System.out.println("PASS: clarity, shadow tones, original fidelity, crop/rotation, bit packing");
    }
    public static void main(String[] args){
        checkClarity();
        int[] a=new int[W*128];Arrays.fill(a,gray(128));
        Raster r=new Raster(new Source(a,W,128),0,false);
        check(count(draw(r,TEXT,128,false))==0&&count(draw(r,TEXT,129,false))==a.length,"cutoff");
        check(count(draw(r,EDGE,240,false))==0,"constant area");
        for(int mode:new int[]{PHOTO,ART}){
            int mid=count(draw(r,mode,140,false));
            check(mid>a.length*.47&&mid<a.length*.53,"mid-gray density");
            check(count(draw(r,mode,40,false))<mid&&mid<count(draw(r,mode,240,false)),"tone control");
            System.out.println("mode "+mode+" mid-gray ink "+mid+"/"+a.length);
        }
        for(int y=0;y<128;y++)for(int x=0;x<W;x++)a[y*W+x]=x<192?BLACK:WHITE;
        r=new Raster(new Source(a,W,128),0,false);
        check(count(draw(r,EDGE,140,false))==256,"Sobel boundary");
        for(int mode=0;mode<3;mode++){
            check(Arrays.equals(draw(r,mode,140,false),a),"black/white fidelity");
            check(draw(r,mode,140,true)[0]==WHITE,"negative");
        }
        int[] pixels=new int[W*173];Random rnd=new Random(721);
        for(int i=0;i<pixels.length;i++)pixels[i]=BLACK|rnd.nextInt(1<<24);
        pixels[0]=BLACK;pixels[W-1]=WHITE;pixels[W*172]=gray(60);pixels[pixels.length-1]=gray(180);
        Source src=new Source(pixels,W,173);
        Raster plain=new Raster(src,0,false),turned=new Raster(src,1,false);
        check(turned.width==384&&turned.height==852,"screen orientation");
        check((turned.gray[0]&255)==60&&(turned.gray[383]&255)==0&&
              (turned.gray[turned.gray.length-1]&255)==255,"clockwise rotation");
        check(Arrays.equals(new Raster(src,4,false).gray,plain.gray),"rotation roundtrip");
        check(new Raster(src,1,true).height==160,"trial size");
        for(int t=0;t<4;t++)for(boolean small:new boolean[]{true,false}){
            Raster img=new Raster(src,t,small);
            for(int mode=0;mode<4;mode++)for(boolean inv:new boolean[]{false,true}){
                int[] rendered=draw(img,mode,140,inv);
                check(Arrays.equals(rendered,draw(img,mode,140,inv)),"render drift");
                verifyJob(rendered);
                if(img.left>0)for(int y=0;y<img.height;y++)check(rendered[y*W]==WHITE,"margin");
            }
        }
        int[] large=new int[1440*1440];
        for(int i=0;i<large.length;i++)large[i]=(i%2==0)?WHITE:BLACK;
        Raster scaled=new Raster(new Source(large,1440,1440),0,false);
        for(byte v:scaled.gray)check((v&255)>=102&&(v&255)<=153,"area sampling");
        check(new Source(new int[]{0},1,1).gray[0]==(byte)255,"transparent");
        for(int w:new int[]{1,2,3,575,576,577}){
            Raster tall=new Raster(new Source(new int[w*1440],w,1440),0,false);
            check(tall.height==(w==577?958:960),"fit to page");
            for(int m=0;m<4;m++){
                int[] page=draw(tall,m,140,false);
                tall.render(m,140,false,100,page);
                check(count(page)==0,"blank page");
            }
        }
        System.out.println("PASS: four modes, tone, rotation, sampling, inversion, padding, all preview bits and tail");
    }
}
