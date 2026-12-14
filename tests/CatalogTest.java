package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import com.k2fsa.sherpa.onnx.*;

public class CatalogTest {
    public static void main(String[] args)throws Exception{
        File data=new File(args[0]),dir=Files.createTempDirectory("catalog").toFile();
        Set<String> names=new HashSet<>();
        for(Catalog p:Catalog.packs.values()){
            if(!new File("app/src/main/assets/phonemes/"+p.tokens).isFile() || p.count>1000 ||
                p.count<1 || !p.hash.matches("[a-f0-9]{64}"))throw new AssertionError(p.key);
            for(int j=0;j<p.count;j++){
                int id=p.base+j;
                if(VoicePacks.speaker(id)!=j || VoicePacks.pack(id)!=p.base || !names.add(Neural.name(id)))
                    throw new AssertionError(p.key);
            }
        }
        System.out.println(names.size()+" catalog selections");
        for(int id:new int[]{48000,67000}){
            File sample=new File(args[1],id==48000?"sample.onnx":"french.onnx");
            Catalog p=Catalog.of(id);
            Files.copy(Paths.get("app/src/main/assets/phonemes",p.tokens),new File(data,id+".txt").toPath(),StandardCopyOption.REPLACE_EXISTING);
            try(InputStream in=new FileInputStream(sample)){VoicePacks.store(dir,id,in,x->{});}
            OfflineTts model=VoicePacks.create(data,dir,id);
            try{
                String text=id==48000?"There was a lighthouse on the island.":"Il était une fois un petit garçon qui aimait lire.";
                GeneratedAudio a=model.generate(text,p.count-1,1f);
                double energy=0;for(float x:a.getSamples())energy+=x*x;
                if(!Double.isFinite(energy)||energy<1)throw new AssertionError();
                System.out.println(p.key+" "+a.getSamples().length+" samples");
            }finally{model.release();}
            try(InputStream raw=new FileInputStream(sample)){
                raw.read();
                VoicePacks.store(dir,id,new SequenceInputStream(new ByteArrayInputStream(new byte[]{127}),raw),x->{});
                throw new AssertionError();
            }catch(IOException expected){if(!VoicePacks.installed(dir,id)||dir.list().length!=1)throw new AssertionError();}
            VoicePacks.file(dir,id).delete();
        }
    }
}
