package app.folio;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Optional local playback-only layers. Narration and exported recordings stay untouched. */
final class Soundscape implements AutoCloseable {
    static final String AMBIENCE="soundscape.ambience", MUSIC="soundscape.music";
    static final String AMBIENCE_VOLUME="soundscape.ambience.volume", MUSIC_VOLUME="soundscape.music.volume";
    private final Handler main;
    private final SharedPreferences prefs;
    private final File folder;
    private final Context context;
    private final Set<String> pending=new HashSet<>();
    private final Map<String,Long> retryAfter=new HashMap<>();
    private volatile boolean closed, ambienceAllowed, musicAllowed;
    private final Layer ambience=new Layer(false), music=new Layer(true);

    Soundscape(Context context,Handler main,SharedPreferences prefs){
        this.main=main;this.prefs=prefs;this.context=context.getApplicationContext();
        folder=new File(context.getFilesDir(),"soundscape-v1");
    }
    void update(List<String> lines,int position,boolean playing){update(lines,position,playing,null);}
    void update(List<String> lines,int position,boolean playing,String cue){
        if(closed)return;
        ambienceAllowed=playing&&prefs.getBoolean(AMBIENCE,false);
        musicAllowed=false;
        if(ambienceAllowed)ambience.select(cue==null?SoundScenes.choose(lines,position,false):track(cue));
        else ambience.stop();
        if(musicAllowed)music.select(SoundScenes.choose(lines,position,true));
        else music.stop();
    }
    void stop(){
        ambienceAllowed=false;musicAllowed=false;
        ambience.stop();music.stop();
    }
    @Override public void close(){
        closed=true;stop();
    }
    private boolean allowed(boolean isMusic){return !closed&&(isMusic?musicAllowed:ambienceAllowed);}
    private File file(SoundScenes.Track t){return new File(folder,t.id+".ogg");}
    private static boolean valid(File f){
        if(!f.isFile()||f.length()<64||f.length()>32L*1024*1024)return false;
        try(InputStream in=new FileInputStream(f)){
            return in.read()=='O'&&in.read()=='g'&&in.read()=='g'&&in.read()=='S';
        }catch(IOException e){return false;}
    }
    /** Queue an optional sound once; changing menus or pausing playback does not interrupt it. */
    private void request(SoundScenes.Track t){
        if(closed||pending.contains(t.id)||SystemClock.elapsedRealtime()<retryAfter.getOrDefault(t.id,0L))return;
        pending.add(t.id);
        DownloadWork.sound(context,t);
        final androidx.work.WorkManager manager=androidx.work.WorkManager.getInstance(context);
        main.postDelayed(new Runnable(){public void run(){
            if(closed){pending.remove(t.id);return;}
            if(valid(file(t))){pending.remove(t.id);Layer l=t.music?music:ambience;if(allowed(t.music)&&l.wanted==t)l.select(t);return;}
            com.google.common.util.concurrent.ListenableFuture<java.util.List<androidx.work.WorkInfo>> f=manager.getWorkInfosForUniqueWork("sound:"+t.id);
            f.addListener(()->{
                if(closed){pending.remove(t.id);return;}
                try{for(androidx.work.WorkInfo w:f.get())if(!w.getState().isFinished()){main.postDelayed(this,1500);return;}}catch(Exception ignored){}
                pending.remove(t.id);
                if(valid(file(t))){Layer l=t.music?music:ambience;if(allowed(t.music)&&l.wanted==t)l.select(t);}
                else retryAfter.put(t.id,SystemClock.elapsedRealtime()+60000);
            },main::post);
        }},1000);
    }
    static SoundScenes.Track track(String id){for(SoundScenes.Track t:SoundScenes.TRACKS)if(!t.music&&t.id.equals(id))return t;return null;}
    static boolean cached(Context context,SoundScenes.Track t){return valid(new File(new File(context.getFilesDir(),"soundscape-v1"),t.id+".ogg"));}
    static void download(Context context,SoundScenes.Track t,java.util.function.BooleanSupplier stopped)throws IOException{
        File folder=new File(context.getFilesDir(),"soundscape-v1");
        File target=new File(folder,t.id+".ogg"),temp=new File(folder,t.id+".part");
        try{
                if(stopped.getAsBoolean())throw new InterruptedIOException();
                if(!folder.isDirectory()&&!folder.mkdirs()&&!folder.isDirectory())throw new IOException("Cannot create sound cache");
                if(!valid(target)){
                    URL url=new URL("https://commons.wikimedia.org/wiki/Special:FilePath/"+Uri.encode(t.file));
                    HttpURLConnection conn=null;
                    try{
                        for(int redirects=0;;redirects++){
                            if(redirects>5||!"https".equals(url.getProtocol())||
                                !("commons.wikimedia.org".equals(url.getHost())||"upload.wikimedia.org".equals(url.getHost())))throw new IOException("Unexpected audio source");
                            conn=(HttpURLConnection)url.openConnection();
                            conn.setConnectTimeout(12000);conn.setReadTimeout(15000);
                            conn.setInstanceFollowRedirects(false);
                            conn.setRequestProperty("User-Agent","FolioAndroid/1.0 (https://github.com/Cuby2000/Folio)");
                            int status=conn.getResponseCode();
                            if(status>=300&&status<400){
                                String next=conn.getHeaderField("Location");
                                if(next==null)throw new IOException("Missing redirect");
                                url=new URL(url,next);conn.disconnect();conn=null;continue;
                            }
                            if(status!=200)throw new IOException("Audio unavailable: "+status);
                            long length=conn.getContentLengthLong();
                            if(length>32L*1024*1024)throw new IOException("Audio too large");
                            long total=0;
                            try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
                                byte[] buffer=new byte[32768];int n;
                                while((n=in.read(buffer))!=-1){
                                    if(stopped.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                                    total+=n;if(total>32L*1024*1024)throw new IOException("Audio too large");
                                    out.write(buffer,0,n);
                                }
                                out.getFD().sync();
                            }
                            if((length>=0&&total!=length)||!valid(temp))throw new IOException("Invalid audio");
                            if(!temp.renameTo(target))throw new IOException("Cannot save audio");
                            break;
                        }
                    }finally{if(conn!=null)conn.disconnect();}
                }
            if(!valid(target))throw new IOException("Invalid sound");
        }finally{temp.delete();}
    }
    private final class Layer {
        final boolean isMusic;
        SoundScenes.Track wanted,active;
        MediaPlayer player;
        boolean prepared;
        float volume;
        int generation;
        Layer(boolean music){isMusic=music;}
        float targetVolume(){
            int percent=prefs.getInt(isMusic?MUSIC_VOLUME:AMBIENCE_VOLUME,40);
            return Math.max(0,Math.min(100,percent))/100f*(isMusic?.16f:.24f);
        }
        void select(SoundScenes.Track track){
            wanted=track;
            if(track==active&&player!=null){
                if(prepared)fade(targetVolume(),false);
                return;
            }
            if(track!=null&&!valid(file(track)))request(track);
            if(player!=null){
                if(prepared)fade(0,true);
                else{release();startWanted();}
            }else startWanted();
        }
        void startWanted(){
            if(!allowed(isMusic)||wanted==null||!valid(file(wanted)))return;
            final SoundScenes.Track track=wanted;
            final MediaPlayer p=new MediaPlayer();
            player=p;active=track;prepared=false;volume=0;
            try{
                p.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                p.setDataSource(file(track).getAbsolutePath());
                p.setLooping(true);p.setVolume(0,0);
                p.setOnPreparedListener(m->{
                    if(player!=m)return;
                    if(!allowed(isMusic)||wanted!=track){release();startWanted();return;}
                    try{prepared=true;m.start();fade(targetVolume(),false);}
                    catch(RuntimeException e){release();}
                });
                p.setOnErrorListener((m,what,extra)->{
                    if(player==m){release();file(track).delete();retryAfter.put(track.id,SystemClock.elapsedRealtime()+60000);}
                    return true;
                });
                p.prepareAsync();
            }catch(Exception e){release();retryAfter.put(track.id,SystemClock.elapsedRealtime()+60000);}
        }
        void fade(float target,boolean replace){
            if(player==null||!prepared)return;
            final MediaPlayer p=player;final int g=++generation;
            final float initial=volume;
            final long start=SystemClock.elapsedRealtime();
            if(Math.abs(initial-target)<.001f){
                if(replace){release();startWanted();}
                return;
            }
            main.post(new Runnable(){
                public void run(){
                    if(closed||generation!=g||player!=p)return;
                    float x=Math.min(1f,(SystemClock.elapsedRealtime()-start)/850f);
                    volume=initial+(target-initial)*x;
                    try{p.setVolume(volume,volume);}catch(RuntimeException e){release();return;}
                    if(x<1)main.postDelayed(this,40);
                    else if(replace){release();startWanted();}
                }
            });
        }
        void stop(){wanted=null;release();}
        void release(){
            generation++;prepared=false;active=null;volume=0;
            MediaPlayer p=player;player=null;
            if(p!=null)try{p.release();}catch(RuntimeException ignored){}
        }
    }
}
