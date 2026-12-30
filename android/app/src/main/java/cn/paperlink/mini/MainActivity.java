package cn.paperlink.mini;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;
import static android.view.ViewGroup.LayoutParams.*;

@SuppressLint("MissingPermission")
public class MainActivity extends Activity implements Printer.View {
    static final int INK=0xff152f32, TEAL=0xff006c5d, FOG=0xffe6f2ed, DIM=0xff516764, WHITE=Color.WHITE, ORANGE=0xffa03c13;
    static final String[] STATES={"空闲","接收中","打印中","走纸中","异常"};
    Printer p;
    TextView title,info,stats,size,action,scan,tip;
    LinearLayout devices;
    Sheet sheet;
    SeekBar threshold,clarity;
    TextView clarityLabel;
    CheckBox speed;
    ScrollView scroll;
    static final String[] MODES={"文字","照片","动漫","线稿"};
    static final String[] HINTS={
        "适合黑白文字。向右调，更多像素会变黑。",
        "用疏密不同的黑点表现明暗。深色截图可以试试反色。",
        "保留大块明暗对比，适合插画和动漫。",
        "只保留轮廓。向右调可以提取更多细线。"
    };
    final TextView[] tabs=new TextView[4];
    TextView control,hint,reverse,rotate,small;
    boolean syncing;
    int importId;
    final Handler main=new Handler(Looper.getMainLooper());
    final ArrayList<String> logs=new ArrayList<>();
    final HashMap<String,TextView> rows=new LinkedHashMap<>();
    final Runnable pulse=new Runnable(){
        public void run(){refresh();main.postDelayed(this,900);}
    };
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    LinearLayout block(boolean row){
        LinearLayout v=new LinearLayout(this);v.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(row)v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    void add(LinearLayout box,View v,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);lp.topMargin=dp(top);box.addView(v,lp);
    }
    void flex(LinearLayout box,View v,int start){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,WRAP_CONTENT,1);lp.leftMargin=dp(start);box.addView(v,lp);
    }
    TextView text(String s,int sp,int c,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(c);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    TextView btn(String name,boolean hot,View.OnClickListener event){
        TextView v=text(name,15,hot?WHITE:TEAL,true);v.setBackground(bg(hot?TEAL:FOG,13));
        v.setGravity(Gravity.CENTER);v.setMinHeight(dp(46));v.setPadding(dp(10),dp(6),dp(10),dp(6));
        v.setOnClickListener(event);return v;
    }
    LinearLayout card(LinearLayout parent){
        LinearLayout section=block(false);section.setPadding(dp(16),dp(15),dp(16),dp(15));
        section.setBackground(bg(WHITE,20));add(parent,section,14);return section;
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);p=new Printer(this,this);
        scroll=new ScrollView(this);LinearLayout root=block(false);
        root.setPadding(dp(16),dp(14),dp(16),dp(28));scroll.addView(root);
        LinearLayout bar=block(true);flex(bar,text("纸印  /  BLE",24,INK,true),0);
        bar.addView(btn("连接日志",false,v->showLog()));add(root,bar,0);
        LinearLayout device=card(root),top=block(true);
        title=text("Mini-Printer",18,INK,true);flex(top,title,0);
        scan=btn("搜索设备",true,v->searchOrClose());top.addView(scan);add(device,top,0);
        info=text("",14,DIM,false);add(device,info,8);
        stats=text("",15,TEAL,true);add(device,stats,6);
        devices=block(false);add(device,devices,0);
        tip=btn("已重启打印机，清除任务标记",false,v->confirmReset());add(device,tip,10);
        speed=new CheckBox(this);speed.setText("合并多行发送");speed.setChecked(true);
        speed.setTextColor(TEAL);speed.setOnCheckedChangeListener((v,batch)->p.fast=batch);add(device,speed,4);
        LinearLayout edit=card(root),cap=block(true);
        flex(cap,text("纸面预览",18,INK,true),0);size=text("",13,DIM,false);cap.addView(size);add(edit,cap,0);
        TextView expand=btn("放大",false,v->sheet.enlarge());expand.setTextSize(13);
        LinearLayout.LayoutParams zoomLp=new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
        zoomLp.leftMargin=dp(8);cap.addView(expand,zoomLp);
        sheet=new Sheet();add(edit,sheet,10);
        LinearLayout tools=block(true);
        flex(tools,btn("相册",false,v->pick()),0);
        flex(tools,btn("文字 / 表情",false,v->input()),6);
        flex(tools,btn("试印图",false,v->sample()),6);add(edit,tools,10);
        LinearLayout modes=block(true);
        for(int i=0;i<tabs.length;i++){
            final int mode=i;
            tabs[i]=btn(MODES[i],false,v->sheet.changeMode(mode));
            tabs[i].setPadding(dp(2),dp(6),dp(2),dp(6));
            flex(modes,tabs[i],i==0?0:4);
        }
        add(edit,modes,12);
        hint=text("",13,DIM,false);add(edit,hint,8);
        LinearLayout row=block(true);
        control=text("",13,DIM,false);control.setMinWidth(dp(90));row.addView(control);
        threshold=new SeekBar(this);threshold.setMax(200);
        row.addView(threshold,new LinearLayout.LayoutParams(0,dp(44),1));
        threshold.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){sheet.render();}
            public void onProgressChanged(SeekBar s,int x,boolean user){
                if(syncing||!user)return;
                Page page=sheet.page;
                page.levels[page.mode]=x+40;
                updateLevel(page);
                sheet.schedule();
            }
        });add(edit,row,2);
        LinearLayout detail=block(true);
        clarityLabel=text("",13,DIM,false);clarityLabel.setMinWidth(dp(90));detail.addView(clarityLabel);
        clarity=new SeekBar(this);clarity.setMax(100);clarity.setContentDescription("清晰度，零为关闭");
        detail.addView(clarity,new LinearLayout.LayoutParams(0,dp(44),1));
        clarity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){sheet.render();}
            public void onProgressChanged(SeekBar s,int x,boolean user){
                if(syncing||!user)return;
                Page page=sheet.page;page.strengths[page.mode]=x;
                updateLevel(page);sheet.schedule();
            }
        });add(edit,detail,0);
        LinearLayout adjust=block(true);
        rotate=btn("旋转 90°",false,v->sheet.transform(true));
        reverse=btn("反色",false,v->sheet.toggleReverse());
        small=btn("缩小试印",false,v->sheet.transform(false));
        flex(adjust,btn("裁剪",false,v->sheet.crop()),0);
        flex(adjust,rotate,6);flex(adjust,reverse,6);add(edit,adjust,2);
        LinearLayout clean=block(true);
        flex(clean,small,0);
        flex(clean,btn("撤销",false,v->sheet.undo()),6);
        flex(clean,btn("清空",false,v->sheet.set(blank(206))),6);add(edit,clean,6);
        add(edit,text("裁剪后再手写。清晰度调到 0 可关闭增强。",12,DIM,false),8);
        action=btn("打印这一张",true,v->confirmPrint()); action.setTextSize(17);action.setMinHeight(dp(54));add(root,action,14);
        add(root,text("首次试印请先重启空闲的打印机，清掉上次未发完的数据。发送期间请保持此页面打开。",13,DIM,false),10);
        setContentView(scroll);sample();refresh();main.post(pulse);
        log("Android "+Build.VERSION.RELEASE+" · 纸印 1.3 · demo1");
    }
    void updateLevel(Page page){
        clarityLabel.setText("清晰度  "+page.strengths[page.mode]);
        int n=page.levels[page.mode];
        String value=(n>140?"+":"")+(n-140);
        control.setText(page.mode==Raster.TEXT?"阈值  "+n:(page.mode==Raster.EDGE?"细节  ":"深浅  ")+value);
    }
    void syncControls(Page page){
        for(int i=0;i<tabs.length;i++){
            boolean active=i==page.mode;
            tabs[i].setSelected(active);
            tabs[i].setTextColor(active?WHITE:TEAL);
            tabs[i].setBackground(bg(active?TEAL:FOG,13));
        }
        hint.setText(HINTS[page.mode]);
        syncing=true;threshold.setProgress(page.levels[page.mode]-40);
        clarity.setProgress(page.strengths[page.mode]);syncing=false;
        updateLevel(page);
        reverse.setEnabled(page.mode!=Raster.EDGE);
        reverse.setAlpha(page.mode==Raster.EDGE?.4f:1);
        boolean negative=page.invert&&page.mode!=Raster.EDGE;
        reverse.setText(negative?"取消反色":"反色");
        reverse.setBackground(bg(negative?TEAL:FOG,13));reverse.setTextColor(negative?WHITE:TEAL);
        small.setText(page.small?"恢复尺寸":"缩小试印");
        small.setEnabled(page.small||page.raster.height>160);
        small.setAlpha(small.isEnabled()?1f:.45f);
        size.setText("384 × "+page.raster.height+" 点");
    }
    @Override public void log(String s){
        if(logs.size()>=100)logs.remove(0);
        logs.add(new SimpleDateFormat("HH:mm:ss",Locale.CHINA).format(new Date())+"  "+s);
    }
    void showLog(){
        String all=TextUtils.join("\n",logs);
        new AlertDialog.Builder(this).setTitle("连接与发送记录").setMessage(all).setPositiveButton("关闭",null)
              .setNeutralButton("复制记录",(d,i)->{
                getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("纸印",all));toast("已复制");
              }).show();
    }
    @Override public void refresh(){
        if(action==null)return;
        boolean busy=p.sending()||p.waiting;
        speed.setEnabled(!busy);
        title.setText(p.online?"● 已连接":p.connected()?"正在连接":"Mini-Printer");
        title.setTextColor(p.online?TEAL:INK);scan.setText(p.connected()?"断开":"搜索设备");
        scan.setEnabled(!busy);scan.setAlpha(busy?.4f:1);
        info.setText(p.info);
        stats.setVisibility(p.bat<0?View.GONE:View.VISIBLE);
        String state=p.state>=0&&p.state<STATES.length?STATES[p.state]:"未知";
        stats.setText(p.fresh()?"电量 "+p.bat+"%    "+(p.temp==255?"测温无效":p.temp+"°C")+"    "+(p.paper==0?"有纸":"缺纸")+"    "+state:"状态已过期，等待更新");
        stats.setTextColor(p.ready()||busy?TEAL:ORANGE);
        tip.setVisibility(!busy&&p.dirty()&&p.state!=4?View.VISIBLE:View.GONE);
        action.setText(p.sending()?p.info:p.waiting?"等待打印机响应…":p.ready()?"打印这一张":p.connected()?"等待设备就绪":"连接后可打印");
        action.setAlpha(p.ready()||busy?1f:.55f);action.setEnabled(p.ready());
        if(busy)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void confirmReset(){
        new AlertDialog.Builder(this).setTitle("确认已重启打印机？").setMessage("上一次传输未确认结束。请等机器停止工作，关闭打印机再开机，确保 ESP32 重新启动。仅断开蓝牙不能清除缓存。")
            .setNegativeButton("取消",null).setPositiveButton("已重启",(dialog,i)->{p.close("已断开");p.cleared();}).show();
    }
    void searchOrClose(){
        if(p.connected()){p.close("已断开连接");return;}
        if(!permissions()){requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT},7);return;}
        BluetoothAdapter a=getSystemService(BluetoothManager.class).getAdapter();
        if(a==null){p.note("手机不支持蓝牙");return;}
        if(!a.isEnabled()){p.note("请开启手机蓝牙后再搜索");return;}
        devices.removeAllViews();rows.clear();p.search(a);
    }
    boolean permissions(){return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==0 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==0;}
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(code==7){if(permissions())searchOrClose();else p.note("请在应用权限中允许「附近的设备」后重试");}
    }
    @Override public void found(BluetoothDevice d,String signal){
        String id=d.getAddress();
        TextView row=rows.get(id);
        if(row==null){
            row=btn("",false,v->{devices.removeAllViews();rows.clear();p.connect(d);});add(devices,row,8);rows.put(id,row);
            log("发现 Mini-Printer · 尾号 "+id.substring(id.length()-5));
        }
        row.setText("Mini-Printer   "+id.substring(id.length()-5)+"   "+signal+"   连接 ›");
    }
    Bitmap blank(int height){
        Bitmap b=Bitmap.createBitmap(384,height,Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);return b;
    }
    void sample(){
        Bitmap b=blank(160);Canvas c=new Canvas(b);Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);pen.setColor(Color.BLACK);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(2);c.drawRoundRect(12,12,372,147,12,12,pen);
        pen.setStyle(Paint.Style.FILL);pen.setTextSize(31);pen.setFakeBoldText(true);c.drawText("你好，ESP32",32,62,pen);
        pen.setTextSize(17);pen.setFakeBoldText(false);c.drawText("MINI PRINTER   /   384 DOTS",33,96,pen);
        for(int i=33;i<352;i+=9)c.drawRect(i,116,i+3,125,pen);
        sheet.set(b);
    }
    void input(){
        EditText e=new EditText(this);e.setHint("输入文字或用键盘添加表情");e.setMaxLines(6);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        new AlertDialog.Builder(this).setTitle("生成文字小票").setView(e).setNegativeButton("取消",null)
            .setPositiveButton("替换预览",(d,i)->{
                String s=e.getText().toString().trim();if(s.isEmpty())return;
                TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);paint.setTextSize(34);paint.setColor(Color.BLACK);
                StaticLayout layout=StaticLayout.Builder.obtain(s,0,s.length(),paint,352).setAlignment(Layout.Alignment.ALIGN_CENTER).build();
                if(layout.getHeight()>920){toast("文字太长，请分开打印");return;}
                Bitmap b=blank(layout.getHeight()+36);Canvas c=new Canvas(b);c.translate(16,18);layout.draw(c);sheet.set(b);
            }).show();
    }
    void pick(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),8);}
        catch(ActivityNotFoundException ex){toast("未找到系统图片选择器");}
    }
    @Override public void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=8||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri u=data.getData();
        final int token=++importId;
        new Thread(()->{
            try{
                Bitmap decoded=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),u),(decoder,img,src)->{
                    int w=img.getSize().getWidth(),h=img.getSize().getHeight();
                    double ratio=Math.min(1.0,Math.min(2560.0/Math.max(w,h),Math.sqrt(4000000.0/((double)w*h))));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setTargetSize(Math.max(1,(int)Math.round(w*ratio)),Math.max(1,(int)Math.round(h*ratio)));
                });
                Page album=new Page(decoded,Raster.PHOTO);
                main.post(()->{if(!isDestroyed()&&token==importId)sheet.replace(album);});
            }catch(Exception ex){
                main.post(()->{if(!isDestroyed()&&token==importId)toast("图片无法读取，请换一张");});
            }
        }).start();
    }
    void confirmPrint(){
        if(!p.ready())return;
        try{
            sheet.flush();
            final byte[] job=Protocol.encode(pixels(sheet.preview));
            new AlertDialog.Builder(this).setTitle("发送给 Mini-Printer？")
              .setMessage(MODES[sheet.page.mode]+"模式，共 "+job.length/48+" 行，包含 40 行空白走纸。确认装好热敏纸、盖好盖子，收到结束指令后会自动打印。")
              .setNegativeButton("取消",null).setPositiveButton("开始打印",(d,i)->{p.print(job);scroll.smoothScrollTo(0,0);}).show();
        }catch(IllegalArgumentException ex){toast(ex.getMessage());}
    }
    static int[] pixels(Bitmap b){
        int w=b.getWidth(),h=b.getHeight();int[] a=new int[w*h];
        b.getPixels(a,0,w,0,0,w,h);return a;
    }
    static final class Page {
        final Raster.Source original;
        final int[] levels,strengths;
        Raster.Region region;
        Raster raster;
        int mode,turns;
        boolean invert,small;
        Bitmap ink;
        Page(Bitmap b,int mode){
            original=new Raster.Source(pixels(b),b.getWidth(),b.getHeight());
            this.mode=mode;levels=Raster.DEFAULTS.clone();
            strengths=new int[]{55,45,60,35};
            region=original.full(0);
            raster=new Raster(original,0,false);
        }
        Page(Page prev){
            original=prev.original;levels=prev.levels.clone();mode=prev.mode;
            strengths=prev.strengths.clone();region=prev.region;
            turns=prev.turns;small=prev.small;invert=prev.invert;
            raster=prev.raster;ink=prev.ink;
        }
    }
    class Sheet extends View{
        Page page,last;
        Bitmap preview;
        int[] dots;
        float x0,y0;
        final RectF box=new RectF();
        final Paint pen=new Paint();
        final Paint smooth=new Paint(Paint.FILTER_BITMAP_FLAG);
        boolean pending;
        final Runnable redraw=this::render;
        Sheet(){super(MainActivity.this);pen.setStrokeWidth(5);pen.setStrokeCap(Paint.Cap.ROUND);pen.setColor(Color.BLACK);}
        void set(Bitmap b){replace(new Page(b,Raster.TEXT));}
        void replace(Page next){
            importId++;last=page;page=next;
            syncControls(page);render();requestLayout();
        }
        void undo(){
            if(last==null){toast("没有上一步");return;}
            replace(last);last=null;
        }
        void changeMode(int mode){
            if(mode==page.mode)return;
            Page next=new Page(page);next.mode=mode;replace(next);
        }
        void toggleReverse(){
            Page next=new Page(page);next.invert=!next.invert;replace(next);
        }
        void crop(){
            Page before=page;
            CropView editor=new CropView(MainActivity.this,page.original,page.turns,page.region);
            AlertDialog dialog=new AlertDialog.Builder(MainActivity.this)
                .setTitle("拖动边角裁剪，框内可移动")
                .setView(editor).setNegativeButton("取消",null).setNeutralButton("全图",null)
                .setPositiveButton("应用",(d,i)->{
                    if(page!=before)return;
                    Page next=new Page(page);
                    next.region=editor.region();next.small=false;
                    next.raster=new Raster(next.original,next.turns,false,next.region);
                    if(page.ink!=null){
                        // 在相同的底图坐标系内映射手写层，保留选区内的笔迹。
                        Raster old=page.raster,r=next.raster;
                        Raster.Region a=page.region,b=next.region;
                        next.ink=Bitmap.createBitmap(384,r.height,Bitmap.Config.ARGB_8888);
                        Canvas c=new Canvas(next.ink);
                        c.clipRect(r.left,0,r.left+r.width,r.height);
                        c.translate(r.left+(a.x-b.x)*(float)r.width/b.w,(a.y-b.y)*(float)r.height/b.h);
                        c.scale((float)r.width*a.w/(b.w*old.width),(float)r.height*a.h/(b.h*old.height));
                        c.drawBitmap(page.ink,-old.left,0,null);
                    }
                    replace(next);
                }).create();
            dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->editor.reset()));
            dialog.show();
        }
        void transform(boolean rotate){
            Page next=new Page(page);
            if(rotate){
                next.region=page.region.clockwise(page.original.full(page.turns).h);
                next.turns=(page.turns+1)&3;
            }
            else next.small=!page.small;
            Raster old=page.raster;
            Raster r=next.raster=new Raster(page.original,next.turns,next.small,next.region);
            if(page.ink!=null){
                next.ink=Bitmap.createBitmap(384,r.height,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(next.ink);
                c.translate(r.left+r.width/2f,r.height/2f);
                if(rotate)c.rotate(90);
                c.scale((rotate?r.height:r.width)/(float)old.width,(rotate?r.width:r.height)/(float)old.height);
                c.drawBitmap(page.ink,-old.left-old.width/2f,-old.height/2f,null);
            }
            replace(next);
            if(!rotate&&next.small)toast("已等比缩小至最多 160 行");
        }
        void schedule(){if(!pending){pending=true;main.postDelayed(redraw,32);}}
        void flush(){if(pending)render();}
        void render(){
            main.removeCallbacks(redraw);pending=false;
            Raster r=page.raster;
            if(preview==null||preview.getHeight()!=r.height){
                preview=blank(r.height);dots=new int[384*r.height];
            }
            r.render(page.mode,page.levels[page.mode],page.invert,page.strengths[page.mode],dots);
            if(page.ink!=null){
                // 旋转或缩放后按透明度合并笔迹，预览始终只含纯黑、纯白。
                int[] strokes=pixels(page.ink);
                for(int i=0;i<dots.length;i++)if((strokes[i]>>>24)>=128)dots[i]=Raster.BLACK;
            }
            preview.setPixels(dots,0,384,0,0,384,r.height);
            invalidate();
        }
        void enlarge(){
            flush();
            ScrollView scroll=new ScrollView(MainActivity.this);
            ImageView image=new ImageView(MainActivity.this);
            image.setImageBitmap(preview);image.setAdjustViewBounds(true);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            scroll.addView(image,new ScrollView.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
            new AlertDialog.Builder(MainActivity.this).setTitle(MODES[page.mode]+" · "+size.getText())
               .setView(scroll).setPositiveButton("关闭",null).show();
        }
        @Override protected void onMeasure(int w,int h){
            int width=MeasureSpec.getSize(w);
            setMeasuredDimension(width,Math.min(dp(320),Math.max(dp(122),width*page.raster.height/384+dp(12))));
        }
        @Override protected void onDraw(Canvas c){
            c.drawColor(0xffe7ebe8);
            float scale=Math.min((getWidth()-dp(12))/384f,(getHeight()-dp(12))/(float)preview.getHeight());
            float w=384*scale/2,h=preview.getHeight()*scale/2;
            box.set(getWidth()/2f-w,getHeight()/2f-h,getWidth()/2f+w,getHeight()/2f+h);
            c.drawBitmap(preview,null,box,scale<1?smooth:null);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(box.width()<=0||p.sending())return false;
            int a=e.getActionMasked();
            float x=(e.getX()-box.left)*384/box.width(),y=(e.getY()-box.top)*preview.getHeight()/box.height();
            if(a==MotionEvent.ACTION_DOWN){
                if(!box.contains(e.getX(),e.getY()))return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                flush();importId++;last=page;page=new Page(last);
                page.ink=last.ink==null?Bitmap.createBitmap(384,preview.getHeight(),Bitmap.Config.ARGB_8888)
                    :last.ink.copy(Bitmap.Config.ARGB_8888,true);
                x0=x;y0=y;
            }
            if(page.ink!=null&&(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_MOVE||a==MotionEvent.ACTION_UP)){
                new Canvas(page.ink).drawLine(x0,y0,x,y,pen);new Canvas(preview).drawLine(x0,y0,x,y,pen);
                x0=x;y0=y;invalidate();
            }
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        }
    }
    @Override public void onBackPressed(){if(p.sending()||p.waiting){toast("正在处理任务，请稍候");return;}super.onBackPressed();}
    @Override protected void onDestroy(){main.removeCallbacksAndMessages(null);p.close("页面关闭");super.onDestroy();}
}
