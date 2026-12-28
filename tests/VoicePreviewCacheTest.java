package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

public final class VoicePreviewCacheTest {
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("folio-preview-test").toFile();
        byte[] clip=new byte[2048];clip[0]='I';clip[1]='D';clip[2]='3';
        File f=VoicePreviewCache.save(dir,45,new ByteArrayInputStream(clip),()->false);
        if(!Arrays.equals(clip,Files.readAllBytes(VoicePreviewCache.cached(dir,45).toPath())))throw new AssertionError("Cached audio changed");
        if(VoicePreviewCache.cached(dir,46)!=null)throw new AssertionError("Voice IDs share a cache file");
        try{VoicePreviewCache.save(dir,46,new ByteArrayInputStream(new byte[2048]),()->false);throw new AssertionError("Invalid sample accepted");}catch(IOException expected){}
        try{VoicePreviewCache.save(dir,47,new ByteArrayInputStream(clip),()->true);throw new AssertionError("Canceled sample accepted");}catch(InterruptedIOException expected){}
        if(VoicePreviewCache.cached(dir,46)!=null||VoicePreviewCache.cached(dir,47)!=null)throw new AssertionError("Incomplete cache published");
        for(File x:dir.listFiles())if(x.getName().endsWith(".part"))throw new AssertionError("Partial file left behind");
        if(!f.delete()||!dir.delete())throw new AssertionError("Cache cleanup");
        System.out.println("Voice preview cache test passed");
    }
}
