package app.folio;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

/** Local, playback-only ambience. No runtime downloads and no changes to saved narration. */
final class Soundscape implements AutoCloseable {
    static final String AMBIENCE="soundscape.ambience.v2";
    static final String AMBIENCE_VOLUME="soundscape.ambience.volume";
    private final Context context;
    private final Handler main;
    private final SharedPreferences prefs;
    private final Set<String> unavailable=new HashSet<>();
    private boolean closed,allowed;
    private SoundScenes.Track wanted,active;
    private MediaPlayer player;
    private boolean prepared;
    private float volume,target=-1;
    private int generation;
    private boolean replacing;
    private String state="Off";
    private Runnable onChange;
    private final Map<String,String> catalog;
    Soundscape(Context context,Handler main,SharedPreferences prefs){
        this.context=context.getApplicationContext();this.main=main;this.prefs=prefs;
        catalog=readCatalog(this.context);
        prefs.edit().remove("soundscape.music").remove("soundscape.music.volume").apply();
    }
    static Map<String,String> readCatalog(Context c){
        Map<String,String> out=new LinkedHashMap<>();
        try(InputStream in=c.getAssets().open("ambience/manifest.json");ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
            byte[] block=new byte[4096];for(int n;(n=in.read(block))!=-1;)buffer.write(block,0,n);
            JSONObject json=new JSONObject(buffer.toString("UTF-8"));
            for(SoundScenes.Track t:SoundScenes.TRACKS)if(json.has(t.id)){
                try(AssetFileDescriptor fd=c.getAssets().openFd("ambience/"+t.id+".mp3")){
                    if(fd.getLength()>4000)out.put(t.id,json.getJSONObject(t.id).optString("source"));
                }catch(IOException ignored){}
            }
        }catch(Exception ignored){}
        return out;
    }
    static String library(Context c,boolean es){
        Map<String,String> ready=readCatalog(c);StringBuilder names=new StringBuilder();
        for(SoundScenes.Track t:SoundScenes.TRACKS)if(ready.containsKey(t.id)){
            if(names.length()>0)names.append(" · ");names.append(es?t.es:t.name);
        }
        return names.length()==0?(es?"No hay sonidos disponibles":"No bundled sounds available"):names.toString();
    }
    static String credits(Context context){
        Map<String,String> ready=readCatalog(context);StringBuilder out=new StringBuilder();
        for(SoundScenes.Track t:SoundScenes.TRACKS)if(ready.containsKey(t.id)){
            out.append(t.name).append(" — ");
            if("recording".equals(ready.get(t.id)))out.append(t.credit).append("\n").append(t.license).append(" · ").append(t.licenseUrl()).append("\n").append(t.source()).append("\nTrimmed, level-adjusted, loop-smoothed and converted to MP3.");
            else out.append("Original synthetic ambience by Folio; no third-party recording used.");
            out.append("\n\n");
        }
        return out.toString();
    }
    void listener(Runnable changed){onChange=changed;}
    String status(){return state;}
    private void state(String value){if(!value.equals(state)){state=value;if(onChange!=null)onChange.run();}}
    private String name(SoundScenes.Track t){return Ui.locale().getLanguage().equals("es")?t.es:t.name;}
    void update(List<String> lines,int pos,boolean playing){update(SoundScenes.choose(lines,pos,false),playing);}
    void update(SoundScenes.Track match,boolean playing){
        if(closed)return;
        allowed=playing&&prefs.getBoolean(AMBIENCE,false);
        if(!allowed){stop();return;}
        if(match!=null&&(!catalog.containsKey(match.id)||unavailable.contains(match.id))){
            select(null);state("Sound unavailable · narration only");return;
        }
        select(match);
        if(match==null)state("No matching scene · narration only");
    }
    private float level(){return Math.max(0,Math.min(100,prefs.getInt(AMBIENCE_VOLUME,40)))/100f*.32f;}
    private void select(SoundScenes.Track next){
        wanted=next;
        if(player!=null&&active==next){
            if(prepared)fade(level(),false);
            return;
        }
        if(player!=null){
            if(prepared){fade(0,true);return;}
            release();
        }
        startWanted();
    }
    private void startWanted(){
        if(closed||!allowed||wanted==null||!catalog.containsKey(wanted.id))return;
        final SoundScenes.Track track=wanted;
        final MediaPlayer p=new MediaPlayer();
        active=track;player=p;prepared=false;volume=0;target=-1;
        state("Loading · "+name(track));
        try(AssetFileDescriptor fd=context.getAssets().openFd("ambience/"+track.id+".mp3")){
            p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            p.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            p.setLooping(true);p.setVolume(0,0);
            p.setOnPreparedListener(m->{
                if(player!=m)return;
                if(!allowed||wanted!=track){release();startWanted();return;}
                try{prepared=true;m.start();state("Playing · "+name(track));fade(level(),false);}
                catch(RuntimeException e){failed(track);}
            });
            p.setOnErrorListener((m,what,extra)->{if(player==m)failed(track);return true;});
            p.prepareAsync();
        }catch(Exception e){failed(track);}
    }
    private void failed(SoundScenes.Track t){unavailable.add(t.id);release();state("Sound unavailable · narration only");}
    private void fade(float next,boolean replace){
        if(player==null||!prepared)return;
        // Repeated sentence updates must not reset an in-progress fade.
        if(Math.abs(target-next)<.0001f&&replacing==replace)return;
        target=next;replacing=replace;
        final MediaPlayer p=player;final int g=++generation;
        final float initial=volume;final long start=SystemClock.elapsedRealtime();
        if(Math.abs(initial-next)<.001f){
            if(replace){release();startWanted();}return;
        }
        main.post(new Runnable(){public void run(){
            if(closed||generation!=g||player!=p)return;
            float x=Math.min(1,(SystemClock.elapsedRealtime()-start)/700f);
            volume=initial+(next-initial)*x;
            try{p.setVolume(volume,volume);}catch(RuntimeException e){if(active!=null)failed(active);else release();return;}
            if(x<1)main.postDelayed(this,35);
            else if(replace){release();startWanted();}
        }});
    }
    void stop(){allowed=false;wanted=null;release();state(prefs.getBoolean(AMBIENCE,false)?"Ready · waiting for narration":"Off");}
    private void release(){
        generation++;active=null;prepared=false;volume=0;target=-1;replacing=false;
        MediaPlayer p=player;player=null;if(p!=null)try{p.release();}catch(RuntimeException ignored){}
    }
    @Override public void close(){closed=true;stop();onChange=null;}
}
