package app.folio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** The demo owns separate generations. Replacing a demo never deletes book editions or voice-library previews. */
final class DemoAudioStore {
    static final long BUDGET=400_000_000L;
    final File root;
    DemoAudioStore(File parent,String lang){if(!lang.matches("[a-z]{2,8}"))throw new IllegalArgumentException("Invalid demo language");root=new File(parent,lang);}
    synchronized File active(){
        String name="initial";File pointer=new File(root,"active");
        try{if(pointer.isFile()&&pointer.length()<80){String value=new String(Files.readAllBytes(pointer.toPath()),StandardCharsets.UTF_8).trim();if(value.matches("batch-[0-9a-f-]{36}")&&new File(root,value).isDirectory())name=value;}}catch(IOException ignored){}
        return new File(root,name);
    }
    synchronized File stage()throws IOException{
        if(!root.isDirectory()&&!root.mkdirs()&&!root.isDirectory())throw new IOException("Demo storage unavailable");
        File dir=new File(root,"batch-"+UUID.randomUUID());if(!dir.mkdir())throw new IOException("Cannot create demo generation");return dir;
    }
    synchronized void publish(File stage)throws IOException{
        if(!stage.isDirectory()||!stage.getParentFile().equals(root)||!stage.getName().matches("batch-[0-9a-f-]{36}"))throw new IOException("Invalid demo generation");
        File old=active(),tmp=File.createTempFile("active-",".part",root);
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(stage.getName().getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
            Files.move(tmp.toPath(),new File(root,"active").toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{tmp.delete();}
        if(!old.equals(stage))erase(old);
    }
    synchronized void discard(File stage){if(stage!=null&&stage.getParentFile().equals(root)&&!stage.equals(active()))erase(stage);}
    private static void erase(File f){File[] children=f.listFiles();if(children!=null)for(File child:children)erase(child);f.delete();}
}
