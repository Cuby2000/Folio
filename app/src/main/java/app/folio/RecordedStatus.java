package app.folio;
import java.io.*;
import java.util.*;
import android.widget.TextView;

/** Scan disk off the UI thread. Track complete editions independently; never combine
 * fragments from different voices into a supposedly complete recording. */
final class RecordedStatus {
    static final class Stat {
        long bytes;
        int best,editions;
        boolean complete;
        String text(Reader r){
            return (complete?"✓ Recorded":best+"% recorded")+" · "+android.text.format.Formatter.formatFileSize(r,bytes);
        }
    }
    static Map<String,Stat> scan(File root){
        Map<String,Stat> result=new HashMap<>();
        for(Recording rec:Recording.all(root)){
            int saved=0;long bytes=0;
            File[] files=rec.dir.listFiles();
            if(files==null)continue;
            for(File f:files){
                String name=f.getName();
                if(!f.isFile()||f.length()<=0)continue;
                if(name.matches("[0-9]{1,7}\\.pcm")){
                    int index=Integer.parseInt(name.substring(0,name.length()-4));
                    if(!name.equals(index+".pcm")||index>=rec.total||!rec.hasPart(index))continue;
                    saved++;bytes+=f.length();
                }else if(name.equals("info")||name.matches("[0-9]{1,7}\\.words"))bytes+=f.length();
            }
            if(saved==0)continue;
            Stat s=result.computeIfAbsent(rec.book,k->new Stat());s.bytes+=bytes;s.editions++;
            s.best=Math.max(s.best,(int)(100L*saved/Math.max(1,rec.total)));
            s.complete|=saved==rec.total;
        }
        return result;
    }
    final Reader r;
    private Map<String,Stat> data=Collections.emptyMap();
    private static final class Binding {
        final String key;final boolean compact;
        Binding(String key,boolean compact){this.key=key;this.compact=compact;}
    }
    private final WeakHashMap<TextView,Binding> labels=new WeakHashMap<>();
    private long next;
    private boolean scanning;
    RecordedStatus(Reader r){this.r=r;}
    String edition(String id){Stat s=data.get(id);return s==null?"":s.text(r);}
    String group(String key){return group(key,false);}
    private String group(String key,boolean compact){
        if(r.n==null)return "";
        long bytes=0;int best=0,complete=0,available=0;
        List<String> members=BookEditions.members(r.n,key);
        for(String id:members){Stat s=data.get(id);if(s==null)continue;available++;bytes+=s.bytes;best=Math.max(best,s.best);if(s.complete)complete++;}
        if(available==0)return "";
        String label=complete>0?(members.size()>1?"✓ "+complete+"/"+members.size()+" languages recorded":"✓ Recorded"):best+"% recorded";
        if(compact){
            label=complete>0?(members.size()>1?"✓ "+complete+"/"+members.size()+" recorded":"✓ Recorded"):best+"% recorded";
            return label+"\n"+android.text.format.Formatter.formatFileSize(r,bytes);
        }
        return label+" · "+android.text.format.Formatter.formatFileSize(r,bytes);
    }
    void bind(TextView view,String key){bind(view,key,false);}
    void bindShelf(TextView view,String key){bind(view,key,true);}
    private void bind(TextView view,String key,boolean compact){Binding binding=new Binding(key,compact);labels.put(view,binding);paint(view,binding);refresh();}
    private void paint(TextView view,Binding binding){
        String label=group(binding.key,binding.compact);view.setText(label);
        if(binding.compact)view.setContentDescription(group(binding.key));
        view.setVisibility(label.isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);
    }
    void refresh(){
        if(r.n==null||r.isDestroyed()||scanning)return;
        long now=android.os.SystemClock.elapsedRealtime();if(now<next)return;
        next=now+5000;scanning=true;
        File root=r.n.recordings();
        new Thread(()->{
            Map<String,Stat> result=scan(root);
            r.runOnUiThread(()->{scanning=false;if(r.isDestroyed())return;data=result;for(Map.Entry<TextView,Binding> e:new ArrayList<>(labels.entrySet()))if(e.getKey()!=null)paint(e.getKey(),e.getValue());});
        },"Folio recording sizes").start();
    }
}
