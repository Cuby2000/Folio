package app.folio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class ImportCheckpointTest {
    public static void main(String[] args) throws Exception {
        File root=Files.createTempDirectory("folio-checkpoint-test").toFile();
        try{
            File page=new File(root,"pdfbox-1");
            ImportCheckpoint.write(page,"Scanned page 1\nText with accents: ășț\u0000");
            String saved=ImportCheckpoint.read(page);
            if(!saved.equals("Scanned page 1\nText with accents: ășț\u0000"))throw new AssertionError("complete page text");
            if(new File(root,"pdfbox-1.part").exists())throw new AssertionError("no unfinished page");
            File second=new File(root,"native-2.part");
            Files.write(second.toPath(),"partial".getBytes(StandardCharsets.UTF_8));
            if(new File(root,"native-2").exists())throw new AssertionError("partial page is never a completed checkpoint");
            ImportCheckpoint.remove(root);
            if(root.exists())throw new AssertionError("job cleanup");
            System.out.println("Import checkpoint tests passed");
        }finally{ImportCheckpoint.remove(root);}
    }
}
