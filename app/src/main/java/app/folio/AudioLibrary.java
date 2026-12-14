package app.folio;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.format.Formatter;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static app.folio.Reader.*;

final class AudioLibrary extends Dialog {
    final Reader r;
    final Narrator n;
    LinearLayout list;
    TextView summary,make;
    volatile boolean canceled;
    boolean running;
    ProgressBar bar;
    TextView progress;
    int revision;
    AudioLibrary(Reader r){
        super(r,android.R.style.Theme_Material_Light_NoActionBar);
        this.r=r;n=r.n;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,10);
        Window w=getWindow();w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(10),i.right+r.dp(18),i.bottom+r.dp(10));return in;
        });
        setContentView(root);
        LinearLayout head=r.box(false);root.addView(head,-1,-2);
        TextView title=r.label("Saved audio",28,INK,true);title.setTypeface(Typeface.SERIF,1);r.flex(head,title);
        head.addView(r.chip("Done",this::dismiss));
        summary=r.label("Checking recordings…",14,MUTED,false);r.pad(summary,0,12);root.addView(summary,-1,-2);
        LinearLayout panel=r.box(true);panel.setBackground(r.round(INK,20));r.pad(panel,16,14);root.addView(panel,-1,-2);
        TextView caption=r.label(n.archive==null?"CURRENT BOOK":"PLAYING FROM STORAGE",11,0xffffce9e,true);
        caption.setLetterSpacing(.13f);panel.addView(caption);
        TextView book=r.label(n.title,19,Color.WHITE,true);book.setMaxLines(2);r.pad(book,0,6);panel.addView(book);
        progress=r.label("",14,0xffddede7,false);panel.addView(progress);
        bar=new ProgressBar(r,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(n.lines.size());
        panel.addView(bar,-1,r.dp(16));
        make=r.chip("Make full audiobook",()->{
            if(running){cancelJob();return;}
            if(n.archive!=null){dismiss();n.open(original(n.archive));return;}
            confirm();
        });
        make.setBackground(r.round(0xffffd2a7,25));r.pad(make,6,13);panel.addView(make,-1,-2);
        ScrollView scroll=new ScrollView(r);list=r.box(true);scroll.addView(list,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        reload();
    }
    String original(Recording rec){return n.books.contains(rec.book)?rec.book:Narrator.SAMPLE;}
    String size(long bytes){return Formatter.formatFileSize(r,bytes);}
    static final class Item {
        final Recording rec;
        final int[] indices;
        final long bytes;
        Item(Recording rec){this.rec=rec;indices=rec.indices();bytes=rec.bytes(indices);}
    }
    void reload(){
        int request=++revision;
        Recording target=n.archive==null?n.edition():n.archive;
        n.worker.execute(()->{
            List<Item> items=new ArrayList<>();
            for(Recording rec:Recording.all(n.recordings())){
                Item item=new Item(rec);
                if(item.bytes>0)items.add(item);
            }
            n.main.post(()->{
                if(!isShowing() || request!=revision || running)return;
                list.removeAllViews();
                long total=0;int count=0;
                Map<String,List<Item>> groups=new LinkedHashMap<>();
                for(Item item:items){
                    total+=item.bytes;
                    if(item.rec.dir.equals(target.dir))count=item.indices.length;
                    groups.computeIfAbsent(n.audioGroup(item.rec.book),k->new ArrayList<>()).add(item);
                }
                for(List<Item> group:groups.values()){
                    groupHeader(group);
                    for(Item item:group)row(item);
                }
                summary.setText(size(total)+" saved  ·  "+size(r.getFilesDir().getUsableSpace())+" free");
                TextView note=r.label("Folio keeps generated sentences until you delete that recording. Export a WAV to keep a copy outside the app.",14,MUTED,false);
                r.pad(note,4,16);list.addView(note);
                progress.setText(target.voice+"  ·  "+r.rate(target.speed)+"  ·  "+count+" / "+target.total+" saved");
                bar.setMax(target.total);bar.setProgress(count);
                make.setEnabled(true);
                if(n.archive!=null)make.setText(n.books.contains(target.book) || Narrator.SAMPLE.equals(target.book)?"Open source book":"Open sample book");
                else if(count==target.total){make.setText("Audiobook complete");make.setEnabled(false);}
                else make.setText(count==0?"Make full audiobook":"Generate remaining audio");
            });
        });
    }
    String language(Recording rec){return TranslationJob.language(n.language(rec.book));}
    String rootName(Recording rec){
        return n.books.getString(n.family(rec.book),n.prefs.getString("base."+rec.book,rec.title));
    }
    void groupHeader(List<Item> group){
        Recording first=group.get(0).rec;
        long total=0;
        for(Item item:group)total+=item.bytes;
        LinearLayout head=r.box(false);r.pad(head,2,4);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=r.dp(14);list.addView(head,params);
        LinearLayout text=r.box(true);r.flex(head,text);
        TextView title=r.label(rootName(first),16,INK,true);title.setMaxLines(2);text.addView(title);
        text.addView(r.label(language(first)+" · "+size(total),14,MUTED,true));
        TextView remove=r.chip("Delete audio",()->removeGroup(group,true));
        remove.setTextColor(0xff913b27);remove.setBackground(r.round(0xfffcece5,18));
        remove.setContentDescription("Delete "+language(first)+" audio for "+rootName(first));head.addView(remove);
    }
    void row(Item item){
        Recording rec=item.rec;
        LinearLayout card=r.box(true);card.setBackground(r.round(Color.WHITE,18));r.pad(card,14,12);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=r.dp(12);list.addView(card,lp);
        TextView name=r.label(rec.voice+" · "+r.rate(rec.speed),18,INK,true);name.setMaxLines(2);card.addView(name);
        long seconds=item.bytes/(2*rec.hz);
        String duration=String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60);
        TextView sub=r.label(language(rec)+" · "+duration+"\n"+
            item.indices.length+" of "+rec.total+" sentences  ·  "+size(item.bytes),14,MUTED,false);
        r.pad(sub,0,9);card.addView(sub);
        LinearLayout actions=r.box(false);card.addView(actions,-1,-2);
        String[] labels={"Play","Export","Delete"};
        Runnable[] ops={()->{dismiss();n.open(rec.dir.getName(),true);},()->export(item),()->removeGroup(Collections.singletonList(item),false)};
        for(int i=0;i<3;i++){
            if(i>0)actions.addView(new Space(r),r.dp(6),1);
            TextView t=r.chip(labels[i],ops[i]);r.pad(t,1,12);r.flex(actions,t);
            if(i==2){t.setTextColor(0xff933823);t.setBackground(r.round(0xfffcece5,20));}
        }
    }
    void export(Item item){
        if(item.bytes>0xffffffffL-36){n.message("This recording exceeds the 4 GB WAV limit.");return;}
        Recording rec=item.rec;
        r.exportDir=rec.dir.getName();
        String file=n.books.getString(rec.book,rec.title)+" - "+rec.voice+" "+r.rate(rec.speed);
        if(item.indices.length!=rec.total)file+=" (partial)";
        dismiss();
        r.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/wav").putExtra(Intent.EXTRA_TITLE,file.replace('/','-')+".wav"),13);
    }
    static void write(Reader r,String key,Uri uri){
        Context c=r.getApplicationContext();
        r.busy=true;r.exporting=true;r.show();
        new Thread(()->{
            String message;
            try(OutputStream out=c.getContentResolver().openOutputStream(uri,"wt")){
                Recording rec=new Recording(new File(new File(c.getFilesDir(),"recordings"),key));
                rec.wav(out,rec.indices());
                message="WAV export complete";
            }catch(Exception ex){message="Export failed. Check available space and try again.";}
            String result=message;
            r.runOnUiThread(()->{r.busy=false;r.exporting=false;if(!r.isDestroyed())r.show();Toast.makeText(c,result,Toast.LENGTH_LONG).show();});
        },"WAV export").start();
    }
    void removeGroup(List<Item> items,boolean wholeLanguage){
        Recording first=items.get(0).rec;
        String description=wholeLanguage?language(first)+" · "+items.size()+" recording(s)":first.voice+" · "+r.rate(first.speed);
        new AlertDialog.Builder(r).setTitle(wholeLanguage?"Delete all "+language(first)+" audio?":"Delete recording?")
            .setMessage(rootName(first)+"\n"+description+"\n\nThe text, other languages and exported files stay on your phone. This cannot be undone.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,i)->{
                String current=n.archive==null?n.edition().dir.getName():n.id;
                for(Item item:items)if(current.equals(item.rec.dir.getName())){
                    n.pause();
                    if(n.archive!=null){dismiss();n.open(original(item.rec));}
                    break;
                }
                n.worker.execute(()->{
                    for(Item item:items){
                        Recording rec=item.rec;
                        try{
                            rec.delete();
                            String key=rec.dir.getName();
                            android.content.SharedPreferences.Editor edit=n.prefs.edit().remove(key);
                            for(String prefix:new String[]{"count.","recent.","done.","marks."})edit.remove(prefix+key);
                            if(key.equals(n.prefs.getString("last","")))edit.putString("last",original(rec));
                            edit.apply();
                        }catch(IOException e){n.main.post(()->n.message("Could not delete all audio."));}
                    }
                    n.main.post(()->{if(isShowing())reload();});
                });
            }).show();
    }
    void confirm(){
        if(!VoicePacks.installed(r.getNoBackupFilesDir(),n.speaker)){
            dismiss();r.voices();return;
        }
        if(n.speaker<0 && !n.ready){n.message("Select a working offline voice first.");return;}
        new AlertDialog.Builder(r).setTitle("Generate missing sentences?")
            .setMessage("Playback will pause. Keep this screen open while Folio works. You can stop and resume later. Allow about 175 MB per hour of audio.")
            .setNegativeButton("Cancel",null).setPositiveButton("Generate",(d,i)->generate()).show();
    }
    void generate(){
        n.pause();n.finishSession();n.making=true;running=true;canceled=false;
        int request=++revision;
        Recording rec=n.edition();List<String> text=n.lines;int speaker=n.speaker;
        make.setText("Stop generating");list.removeAllViews();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        n.worker.execute(()->{
            boolean error=false;
            try{
                for(int i=0;i<text.size() && !canceled;i++){
                    if(!rec.part(i).isFile()){
                        if(speaker>=0)n.neural.generate(rec,i,text.get(i),speaker,rec.speed).get();
                        else phone(rec,i,text.get(i));
                    }
                    int done=i+1;
                    if(done%25==0 || done==text.size() || !rec.part(done).exists())
                        n.main.post(()->{if(isShowing() && request==revision){
                            bar.setProgress(done);progress.setText(done+" of "+rec.total+" sentences ready");
                        }});
                }
            }catch(Exception ex){error=true;}
            boolean failed=error;
            n.main.post(()->{
                n.making=false;running=false;
                if(isShowing()){
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    reload();
                    n.message(canceled?"Progress saved":failed?"Stopped. Check storage or try another voice.":"Audiobook saved");
                }
            });
        });
    }
    void phone(Recording rec,int index,String text)throws Exception{
        File temp=File.createTempFile("render",".wav",r.getCacheDir());
        PhoneAudio audio=new PhoneAudio("make"+System.nanoTime(),rec,index);
        try{
            n.capture=audio;
            n.engine.setSpeechRate(rec.speed);
            if(canceled || n.engine.synthesizeToFile(text,null,temp,audio.token)!=0
                || !audio.done.await(120,TimeUnit.SECONDS))throw new IOException();
            rec.save(index,audio.clip(),audio.ticket);
        }finally{n.capture=null;temp.delete();}
    }
    void cancelJob(){
        canceled=true;
        if(n.speaker<0){
            PhoneAudio pending=n.capture;
            n.engine.stop();
            if(pending!=null)pending.done.countDown();
        }
        make.setText("Finishing sentence…");
    }
    public void dismiss(){
        if(running)cancelJob();
        super.dismiss();
    }
}
