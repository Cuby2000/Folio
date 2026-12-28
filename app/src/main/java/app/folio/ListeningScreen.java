package app.folio;

import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import static app.folio.Reader.*;

final class ListeningScreen extends ScrollView {
    final Reader r;
    final FrameLayout art;
    final LinearLayout layout,details,actions;
    final TextView title,author,chapter,elapsed,remaining,rate,ambience;
    final Icons play;
    final SeekBar seek;
    final ActivityPulse bufferingPulse;
    boolean dragging;
    String coverId="";
    ListeningScreen(Reader r){
        super(r);this.r=r;
        setBackground(GlassUI.backdrop(r));setFillViewport(true);setVerticalScrollBarEnabled(false);
        LinearLayout content=r.box(true);r.pad(content,16,10);addView(content,-1,-2);
        LinearLayout header=r.box(false);content.addView(header,-1,-2);
        r.icon(header,"Left",40,0,INK,r::homeMenu).setContentDescription("Home");
        LinearLayout name=r.box(true);r.flex(header,name);
        title=center(name,22,INK);title.setTypeface(r.display);
        author=center(name,14,MUTED);
        r.icon(header,"Bookmark",38,0,INK,()->new ReadingTools(r).bookmarks());
        r.icon(header,"More",38,0,INK,r::allTools);
        layout=r.box(true);layout.setGravity(Gravity.CENTER);content.addView(layout,-1,-2);
        art=new FrameLayout(r);art.setBackground(GlassUI.solid(r,MINT,18));art.setClipToOutline(true);
        art.setElevation(r.dp(8));layout.addView(art);
        details=r.box(true);layout.addView(details);
        LinearLayout chapters=r.box(false);details.addView(chapters,-1,-2);
        r.icon(chapters,"Left",36,0,INK,()->r.chapterStep(-1)).setContentDescription("Previous chapter");
        chapter=r.label("",18,INK,false);chapter.setTypeface(r.prose);chapter.setGravity(Gravity.CENTER);
        chapter.setMaxLines(2);chapter.setEllipsize(TextUtils.TruncateAt.END);r.flex(chapters,chapter);
        chapter.setOnClickListener(v->r.sections());
        r.icon(chapters,"Right",36,0,INK,()->r.chapterStep(1)).setContentDescription("Next chapter");
        seek=new SeekBar(r);Controls.slider(r,seek);details.addView(seek,-1,r.dp(36));
        seek.setContentDescription("Listening position");
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;}
            public void onStopTrackingTouch(SeekBar b){dragging=false;move(b.getProgress());}
            void move(int i){if(timed())r.seekTime(i);else r.jump(i);}
            public void onProgressChanged(SeekBar b,int i,boolean user){if(user&&!dragging)move(i);}
        });
        LinearLayout times=r.box(false);r.pad(times,8,0);details.addView(times,-1,-2);
        elapsed=r.label("",12,MUTED,false);r.flex(times,elapsed);
        bufferingPulse=new ActivityPulse(r);times.addView(bufferingPulse,r.dp(30),r.dp(16));
        remaining=r.label("",12,MUTED,false);times.addView(remaining);
        LinearLayout row=r.box(false);row.setGravity(Gravity.CENTER);r.pad(row,0,12);details.addView(row,-1,-2);
        play=r.transport(row,62);
        actions=r.box(false);details.addView(actions,-1,-2);
        rate=tool("Clock","Speed",r::speedMenu);
        tool("Chapters","Chapters",r::sections);
        tool("Book","Read Along",r::readAlong);
        tool("Voice","Voices",r::voiceHub);
        tool("More","More",r::allTools);
        ambience=r.actionButton("Ambience off",r::toggleAmbience,false);details.addView(ambience,-1,-2);
        ambience.setOnLongClickListener(v->{new ReadingTools(r).soundscape();return true;});
        r.pad(r.qwenGeneration,0,8);resize();
    }
    void resize(){
        android.content.res.Configuration c=getResources().getConfiguration();
        int width=r.navigationRoot.getWidth()>0?Math.round(r.navigationRoot.getWidth()/getResources().getDisplayMetrics().density):c.screenWidthDp;
        int height=r.navigationRoot.getHeight()>0?Math.round(r.navigationRoot.getHeight()/getResources().getDisplayMetrics().density):c.screenHeightDp;
        boolean wide=width>height&&width>=560;
        layout.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        int edge=Math.min(320,Math.min(width-88,wide?Math.min(width/3,height-112):Math.max(168,height-480)));
        edge=r.dp(Math.max(120,edge));
        LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(edge,edge);
        image.setMargins(0,r.dp(16),wide?r.dp(20):0,r.dp(18));art.setLayoutParams(image);
        details.setLayoutParams(new LinearLayout.LayoutParams(wide?0:-1,-2,wide?1:0));
    }
    TextView center(LinearLayout parent,int size,int color){
        TextView t=r.label("",size,color,false);t.setGravity(Gravity.CENTER);t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);parent.addView(t,-1,-2);return t;
    }
    TextView tool(String icon,String name,Runnable action){
        LinearLayout item=r.box(true);item.setGravity(Gravity.CENTER);r.pad(item,1,7);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(r.dp(2),0,r.dp(2),0);
        actions.addView(item,lp);item.setBackground(GlassUI.ripple(r,GlassUI.themed(r,Themes.current(),false,21)));
        int color=icon.equals("Book")?GlassUI.accent():INK;
        r.icon(item,icon,27,0,color,null).setFocusable(false);
        TextView label=center(item,11,color);label.setText(Ui.t(name));label.setSingleLine();
        label.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        item.setOnClickListener(v->action.run());item.setContentDescription(name);GlassUI.pressMotion(item);return label;
    }
    boolean timed(){return !r.n.phoneSpeech()&&r.timeline!=null&&r.timeline.total()>0&&r.timeline.total()<Integer.MAX_VALUE&&r.timeline.count==r.n.lines.size();}
    void refresh(){
        Narrator n=r.n;
        if(n==null||n.loading||n.id==null||n.lines.isEmpty())return;
        String key=n.archive==null?n.id:n.archive.book;
        if(!coverId.equals(key)){
            scrollTo(0,0);
            coverId=key;art.removeAllViews();art.addView(CoverArt.saved(r,key),-1,-1);FolioMotion.cover(art);
            author.setText(CoverArt.author(key));author.setVisibility(author.length()==0?GONE:VISIBLE);
        }
        title.setText(n.title);chapter.setText(r.chapterName());r.refreshAmbienceButton(ambience);
        rate.setText(r.rate(n.speed)+" "+Ui.t("Speed"));Reader.playIcon(play,n.playing);
        tick();
    }
    void tick(){
        if(dragging||r.n==null||r.n.loading||r.n.lines.isEmpty())return;
        Narrator n=r.n;AudioTimeline t=r.timeline;
        long at=r.playhead();
        seek.setMax(timed()?(int)t.total():Math.max(1,n.lines.size()-1));
        seek.setProgress(timed()?(int)at:n.pos);
        elapsed.setText(AudioTimeline.clock(at));bufferingPulse.active(n.castDownloading||n.playing&&n.neural.waiting);
        remaining.setText(n.castDownloading?n.castStatus:n.neural.waiting?"Buffering…":t!=null&&t.count>0?"−"+AudioTimeline.clock(t.total()-at)+" saved":"No saved audio");
    }
}
