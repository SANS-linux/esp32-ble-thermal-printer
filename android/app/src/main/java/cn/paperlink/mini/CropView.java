package cn.paperlink.mini;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** 在未做黑白转换的底图上选取区域。拖动四边或角点缩放，拖动框内移动。 */
final class CropView extends View {
    private final Bitmap image;
    private final int w,h;
    private final RectF frame=new RectF(), box=new RectF(),start=new RectF();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float dp;
    private float x0,y0;
    private int horizontal,vertical;
    private Raster.Region selection;

    CropView(Context context,Raster.Source src,int turns,Raster.Region crop){
        super(context);
        dp=getResources().getDisplayMetrics().density;
        Raster.Region full=src.full(turns);
        w=full.w;h=full.h;selection=crop;
        float ratio=Math.min(1f,1024f/Math.max(w,h));
        int tw=Math.max(1,Math.round(w*ratio)),th=Math.max(1,Math.round(h*ratio));
        image=Bitmap.createBitmap(tw,th,Bitmap.Config.ARGB_8888);
        int[] row=new int[tw];
        for(int y=0;y<th;y++){
            int sy=(2*y+1)*h/(2*th);
            for(int x=0;x<tw;x++){
                int sx=(2*x+1)*w/(2*tw);
                int g=src.gray[src.index(sx,sy,turns)]&255;
                row[x]=0xff000000|g*0x10101;
            }
            image.setPixels(row,0,tw,0,y,tw,1);
        }
    }
    void reset(){selection=new Raster.Region(0,0,w,h);layoutBox();invalidate();}
    Raster.Region region(){return selection;}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec);
        int height=Math.round(Math.min(414*dp,Math.max(182*dp,(width-36*dp)*h/w+36*dp)));
        setMeasuredDimension(width,resolveSize(height,heightSpec));
    }
    @Override protected void onSizeChanged(int width,int height,int oldW,int oldH){
        float scale=Math.min((width-36*dp)/w,(height-36*dp)/h);
        float x=(width-w*scale)*.5f,y=(height-h*scale)*.5f;
        frame.set(x,y,width-x,height-y);layoutBox();
    }
    private void layoutBox(){
        float sx=frame.width()/w,sy=frame.height()/h;
        box.set(frame.left+selection.x*sx,frame.top+selection.y*sy,
            frame.left+(selection.x+selection.w)*sx,frame.top+(selection.y+selection.h)*sy);
    }
    @Override protected void onDraw(Canvas c){
        c.drawColor(0xff142c2e);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
        c.drawBitmap(image,null,frame,paint);
        c.save();c.clipOutRect(box);c.drawColor(0x99000000);c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0x99002f28);paint.setStrokeWidth(4*dp);c.drawRect(box,paint);
        paint.setColor(0xff74f6d5);paint.setStrokeWidth(2*dp);c.drawRect(box,paint);
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(box.left,box.top,6*dp,paint);c.drawCircle(box.left,box.bottom,6*dp,paint);
        c.drawCircle(box.right,box.top,6*dp,paint);c.drawCircle(box.right,box.bottom,6*dp,paint);
    }
    private static float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
    private int side(float v,float lo,float hi){
        float hit=Math.min(23*dp,(hi-lo)*.33f);
        if(v<=lo+hit)return -1;
        if(v>=hi-hit)return 1;
        return 0;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        float x=e.getX(),y=e.getY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                start.set(box);x0=x;y0=y;
                horizontal=side(x,box.left,box.right);vertical=side(y,box.top,box.bottom);
                getParent().requestDisallowInterceptTouchEvent(true);return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                float dx=x-x0,dy=y-y0;
                float minW=Math.min(frame.width(),Math.max(36*dp,frame.width()/w));
                float minH=Math.min(frame.height(),Math.max(36*dp,frame.height()/h));
                box.set(start);
                if(horizontal==0&&vertical==0){
                    box.offset(clamp(dx,frame.left-start.left,frame.right-start.right),
                               clamp(dy,frame.top-start.top,frame.bottom-start.bottom));
                }else{
                    if(horizontal<0)box.left=clamp(start.left+dx,frame.left,start.right-minW);
                    if(horizontal>0)box.right=clamp(start.right+dx,start.left+minW,frame.right);
                    if(vertical<0)box.top=clamp(start.top+dy,frame.top,start.bottom-minH);
                    if(vertical>0)box.bottom=clamp(start.bottom+dy,start.top+minH,frame.bottom);
                }
                int l=Math.round(clamp((box.left-frame.left)*w/frame.width(),0,w-1));
                int t=Math.round(clamp((box.top-frame.top)*h/frame.height(),0,h-1));
                int r=Math.round(clamp((box.right-frame.left)*w/frame.width(),l+1,w));
                int b=Math.round(clamp((box.bottom-frame.top)*h/frame.height(),t+1,h));
                selection=new Raster.Region(l,t,r-l,b-t);invalidate();
                if(e.getActionMasked()==MotionEvent.ACTION_UP)getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);return true;
            default:return true;
        }
    }
}
