package app.folio;

import java.io.*;
import java.nio.file.*;

public final class DownloadTest {
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("folio-resume").toFile();
        File file=new File(dir,"100.download");
        byte[] pack=Files.readAllBytes(Paths.get("downloads/voices/100.onnx"));
        int offset=pack.length/3;
        try{
            VoicePacks.receive(dir,100,file,false,new ByteArrayInputStream(pack,0,offset),p->{});
            throw new AssertionError();
        }catch(IOException expected){
            if(VoicePacks.installed(dir,100)||file.length()!=offset)throw new AssertionError();
        }
        VoicePacks.receive(dir,100,file,true,new ByteArrayInputStream(pack,offset,pack.length-offset),p->{});
        if(!VoicePacks.installed(dir,101)||file.exists())throw new AssertionError();
        pack[0]^=1;
        try{
            VoicePacks.receive(dir,100,file,false,new ByteArrayInputStream(pack),p->{});
            throw new AssertionError();
        }catch(IOException expected){
            if(file.exists()||!VoicePacks.installed(dir,100))throw new AssertionError();
        }
        Files.delete(VoicePacks.file(dir,100).toPath());Files.delete(dir.toPath());
        System.out.println("Partial pack, resume, shared speakers and corrupted replacement passed.");
    }
}
