package app.folio;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.speech.tts.Voice;
import android.text.*;
import android.text.style.BackgroundColorSpan;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class Reader extends Activity {
    static final int PAPER=0xfffffcf6,INK=0xff153f39,MUTED=0xff61736b,MINT=0xffe6efe8,ORANGE=0xfffe9358;
    static final int PAGE=30;
    Narrator n;
    LinearLayout body;
    ScrollView scroll;
    TextView counter,percent,voice,speed,current,follow;
    SeekBar bar;
    Icons play;
    String shown;
    int page=-1,selected=-1;
    boolean dragging,busy,tracking=true,checkingVoices;
    final ArrayList<TextView> rows=new ArrayList<>();
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    void pad(View v,int h,int y){v.setPadding(dp(h),dp(y),dp(h),dp(y));}
    LinearLayout box(boolean vertical){
        LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?1:0);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));
        return t;
    }
    void flex(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    Icons icon(LinearLayout l,String type,int size,int bg,int fg,Runnable action){
        Icons v=new Icons(this,type,fg);
        if(bg!=0)v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33777777),round(bg,size),null));
        if(action!=null)v.setOnClickListener(b->action.run());
        l.addView(v,dp(size),dp(size));return v;
    }
    TextView chip(String s,Runnable action){
        TextView v=label(s,13,INK,true);v.setGravity(Gravity.CENTER);v.setBackground(round(MINT,24));pad(v,12,10);
        v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);
        v.setOnClickListener(b->action.run());return v;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(PAPER);getWindow().setNavigationBarColor(PAPER);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=box(true);root.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return in;
        });
        setContentView(root);
        LinearLayout top=box(false);pad(top,15,8);root.addView(top,-1,-2);
        icon(top,"Brand",36,0,INK,null);
        TextView name=label("Folio",26,INK,true);name.setTypeface(Typeface.SERIF,1);flex(top,name);
        icon(top,"Library",44,0,INK,this::library);top.addView(new Space(this),dp(8),1);
        icon(top,"Add document",44,INK,Color.WHITE,this::add);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=box(true);pad(body,16,6);scroll.addView(body,-1,-2);
        scroll.setOnTouchListener((v,e)->{
            if(e.getAction()==MotionEvent.ACTION_MOVE && n!=null && n.playing){
                tracking=false;follow.setVisibility(View.VISIBLE);
            }
            return false;
        });
        LinearLayout panel=box(true);panel.setBackgroundColor(PAPER);panel.setElevation(dp(9));pad(panel,20,10);
        root.addView(panel,-1,-2);
        LinearLayout info=box(false);panel.addView(info,-1,-2);
        counter=label("Opening…",12,MUTED,true);flex(info,counter);
        follow=label("Follow text",13,INK,true);pad(follow,8,4);follow.setVisibility(View.GONE);
        follow.setOnClickListener(v->{track();center();});info.addView(follow);
        percent=label("",13,INK,true);info.addView(percent);
        bar=new SeekBar(this);bar.setProgressTintList(ColorStateList.valueOf(INK));
        bar.setThumbTintList(ColorStateList.valueOf(INK));bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xffd9e2dd));
        bar.setContentDescription("Reading position");panel.addView(bar,-1,dp(34));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;}
            public void onStopTrackingTouch(SeekBar b){dragging=false;jump(b.getProgress());}
            public void onProgressChanged(SeekBar b,int i,boolean user){
                if(user && n!=null){if(dragging)progress(i);else jump(i);}
            }
        });
        LinearLayout controls=box(false);controls.setGravity(Gravity.CENTER);panel.addView(controls,-1,-2);
        speed=chip("1×",this::speedMenu);flex(controls,speed);
        icon(controls,"Previous sentence",46,0,INK,()->{if(n!=null)jump(n.pos-1);});
        play=icon(controls,"Play",66,INK,Color.WHITE,()->{
            if(n==null)return;
            if(n.playing)n.pause();else{track();n.play();center();}
        });
        icon(controls,"Next sentence",46,0,INK,()->{if(n!=null)jump(n.pos+1);});
        voice=chip("Voice",this::voices);flex(controls,voice);
        bindService(new Intent(this,Narrator.class),connection,BIND_AUTO_CREATE);
    }
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder link){
            n=((Narrator.Link)link).get();n.update=Reader.this::show;show();
        }
        public void onServiceDisconnected(ComponentName name){n=null;}
    };
    protected void onDestroy(){
        if(n!=null)n.update=null;
        unbindService(connection);super.onDestroy();
    }
    void track(){tracking=true;follow.setVisibility(View.GONE);}
    void jump(int i){if(n!=null){track();n.seek(i);center();}}
    void progress(int i){
        int count=n.lines.size();
        counter.setText("Sentence "+(i+1)+" of "+count);
        percent.setText(Math.round(i*100f/Math.max(1,count-1))+"%");
    }
    void show(){
        if(n==null)return;
        play.type=n.playing?"Pause":"Play";play.setContentDescription(play.type);play.invalidate();
        if(n.playing)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        speed.setText(rate(n.speed));
        if(busy||n.loading||n.lines.isEmpty()){counter.setText(busy?"Importing…":"Opening…");return;}
        if(!dragging){bar.setMax(n.lines.size()-1);bar.setProgress(n.pos);progress(n.pos);}
        if(!n.id.equals(shown)||page!=n.pos/PAGE){
            shown=n.id;page=n.pos/PAGE;selected=-1;track();render();
        }
        boolean changed=selected!=n.pos;
        if(changed){
            if(selected>=0){
                current.setBackground(null);current.setTextColor(0xff414941);current.setText(n.lines.get(selected));
            }
            selected=n.pos;current=rows.get(selected%PAGE);
            current.setBackground(round(0xffffebcd,13));current.setTextColor(INK);
        }
        SpannableString s=new SpannableString(n.lines.get(selected));
        if(n.end>n.start && n.start>=0 && n.end<=s.length())
            s.setSpan(new BackgroundColorSpan(0xffffbd80),n.start,n.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        current.setText(s);
        if(tracking && (changed || n.end>0))center();
    }
    void center(){
        scroll.post(()->{
            if(current==null || n==null || current.getLayout()==null || !tracking)return;
            int y=current.getTop()+current.getPaddingTop()+current.getLayout().getLineTop(
                current.getLayout().getLineForOffset(Math.min(current.length(),Math.max(0,n.start))));
            int local=y-scroll.getScrollY(),height=scroll.getHeight();
            if(selected==0 && n.start==0 && y<height-40)scroll.scrollTo(0,0);
            else if(local<8 || local>height*.65f)scroll.smoothScrollTo(0,Math.max(0,y-height/4));
        });
    }
    void render(){
        body.removeAllViews();rows.clear();
        int first=page*PAGE,last=Math.min(n.lines.size(),first+PAGE);
        Artwork art=new Artwork(this);body.addView(art,-1,dp(137));
        LinearLayout captions=box(true);pad(captions,18,6);
        TextView tag=label(n.id.equals(Narrator.SAMPLE)?"FOLIO ORIGINAL":"ON THIS DEVICE",10,INK,true);
        tag.setLetterSpacing(.13f);captions.addView(tag);
        TextView title=label(n.title,23,INK,true);title.setTypeface(Typeface.SERIF,1);
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        captions.addView(title);
        art.addView(captions,Math.min(dp(210),(int)(getResources().getDisplayMetrics().widthPixels*.54)),dp(104));
        art.setOnClickListener(v->library());
        TextView hint=label("Tap a sentence to listen from there",13,MUTED,false);pad(hint,12,14);body.addView(hint);
        if(first>0)body.addView(chip("Previous section",()->jump(first-1)));
        for(int i=first;i<last;i++){
            final int index=i;
            TextView t=label(n.lines.get(i),20,0xff414941,false);t.setTypeface(Typeface.SERIF);
            t.setLineSpacing(dp(4),1.05f);pad(t,13,9);
            t.setOnClickListener(v->{jump(index);if(!n.playing)n.play();});
            body.addView(t,-1,-2);rows.add(t);
        }
        if(last<n.lines.size())body.addView(chip("Next section",()->jump(last)));
        body.addView(new Space(this),1,dp(40));scroll.scrollTo(0,0);
    }
    String rate(float f){return (f==1?"1":Float.toString(f))+"×";}
    void speedMenu(){
        if(n==null)return;
        float[] rates={.6f,.75f,.9f,1,1.1f,1.25f,1.5f,1.75f,2};
        String[] names=new String[rates.length];int sel=0;
        for(int i=0;i<rates.length;i++){names[i]=rate(rates[i]);if(rates[i]==n.speed)sel=i;}
        new AlertDialog.Builder(this).setTitle("Reading speed").setSingleChoiceItems(names,sel,(d,i)->{
            n.speed=rates[i];n.prefs.edit().putFloat("speed",n.speed).apply();n.seek(n.pos);d.dismiss();
        }).show();
    }
    protected void onResume(){
        super.onResume();
        if(checkingVoices && n!=null){
            n.scanVoices();
            show();
        }
        checkingVoices=false;
    }
    void voices(){
        if(n==null)return;
        String[] items=new String[n.voices.size()];
        for(int i=0;i<items.length;i++){
            Voice v=n.voices.get(i);
            items[i]=v.getLocale().getDisplayName()+(v.getQuality()>=Voice.QUALITY_HIGH?" · High quality":"")+"\n"+v.getName();
        }
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Offline voices");
        if(!n.ready)dialog.setMessage(n.error==null?"Checking installed voices…":n.error);
        else dialog.setSingleChoiceItems(items,n.voices.indexOf(n.voice),(d,i)->{
            Voice v=n.voices.get(i);
            if(n.engine.setVoice(v)==0){
                n.voice=v;n.prefs.edit().putString("voice",v.getName()).apply();n.seek(n.pos);
            }else n.message("Voice unavailable.");
            d.dismiss();
        });
        dialog.setPositiveButton("Done",null).setNeutralButton("Voice settings",(d,i)->{
            n.pause();
            checkingVoices=true;
            try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}
            catch(ActivityNotFoundException e){startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
        }).show();
    }
    void library(){
        if(n==null||busy)return;
        ArrayList<String> ids=new ArrayList<>(n.books.getAll().keySet());
        ids.sort(Comparator.comparing(k->n.books.getString(k,""),String.CASE_INSENSITIVE_ORDER));
        ids.add(Narrator.SAMPLE);
        String[] titles=new String[ids.size()];
        for(int i=0;i<ids.size();i++)titles[i]=n.books.getString(ids.get(i),"The Lighthouse Keeper");
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("My library")
            .setSingleChoiceItems(titles,ids.indexOf(n.id),(d,i)->{n.open(ids.get(i));d.dismiss();})
            .setPositiveButton("Add document",(d,i)->add()).setNegativeButton("Close",null);
        if(n.id!=null && !Narrator.SAMPLE.equals(n.id) && !n.loading){
            String key=n.id;
            b.setNeutralButton("Remove current",(d,i)->new AlertDialog.Builder(this)
                .setMessage("Remove “"+n.title+"” from Folio? Your original file will be kept.")
                .setPositiveButton("Remove",(x,y)->{
                    n.books.edit().remove(key).apply();n.prefs.edit().remove(key).apply();deleteFile(key);n.open(Narrator.SAMPLE);
                }).setNegativeButton("Cancel",null).show());
        }
        b.show();
    }
    void add(){
        if(n==null||busy)return;
        new AlertDialog.Builder(this).setTitle("Add to library").setItems(new String[]{"Open a file\nPDF, EPUB, DOCX, ODT, HTML or text","Paste text"},(d,i)->{
            if(i==0){
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(pick,7);
            }else{
                LinearLayout l=box(true);pad(l,20,0);
                EditText name=new EditText(this);name.setHint("Title");name.setSingleLine();l.addView(name,-1,-2);
                EditText text=new EditText(this);text.setHint("Paste or type here");text.setMinLines(4);text.setMaxLines(8);
                l.addView(text,-1,-2);
                new AlertDialog.Builder(this).setTitle("New text").setView(l).setPositiveButton("Save",(a,b)->{
                    String title=name.getText().toString().trim(),s=text.getText().toString();
                    importBook(()->Documents.save(getApplicationContext(),title.isEmpty()?"Untitled":title,s));
                }).setNegativeButton("Cancel",null).show();
            }
        }).show();
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==7 && result==RESULT_OK && data!=null && data.getData()!=null){
            Uri uri=data.getData();
            importBook(()->Documents.load(getApplicationContext(),uri));
        }
    }
    void importBook(java.util.concurrent.Callable<String> task){
        busy=true;if(n!=null)n.pause();
        new Thread(()->{
            try{
                String id=task.call();
                runOnUiThread(()->{busy=false;if(n!=null)n.open(id);else Toast.makeText(getApplicationContext(),"Saved to library",Toast.LENGTH_SHORT).show();});
            }catch(Exception e){
                runOnUiThread(()->{
                    busy=false;show();
                    Toast.makeText(getApplicationContext(),e.getClass()==IOException.class && e.getMessage()!=null?e.getMessage():
                        "Cannot read this file. Try an unlocked document with selectable text.",Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }
}
