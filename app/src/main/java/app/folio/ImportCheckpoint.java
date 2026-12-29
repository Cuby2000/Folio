package app.folio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** A completed page becomes visible only after its whole text is on disk. */
final class ImportCheckpoint {
    static void write(File target,String text) throws IOException {
        File temp=new File(target.getParentFile(),target.getName()+".part");
        try(FileOutputStream out=new FileOutputStream(temp)){
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        if(!temp.renameTo(target))throw new IOException("Could not save import progress");
    }
    static String read(File file) throws IOException {
        if(file.length()>64L*1024*1024)throw new IOException("Invalid saved import page");
        return new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8);
    }
    static void remove(File file){
        if(file.isDirectory()){
            File[] children=file.listFiles();
            if(children!=null)for(File child:children)remove(child);
        }
        file.delete();
    }
}
