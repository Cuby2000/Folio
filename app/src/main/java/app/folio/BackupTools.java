package app.folio;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Export a portable snapshot without copying voice models or dictionary databases. */
final class BackupTools {
    static final int EXPORT=94;
    static void export(Reader r){
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"Folio-backup.zip");
        try{r.startActivityForResult(intent,EXPORT);}catch(ActivityNotFoundException e){Ui.notifyUser("No file picker available");}
    }
    static void write(Reader r,Uri target){
        r.notes.flush();Context c=r.getApplicationContext();
        NoteStore.IO.execute(()->{
            try(OutputStream out=c.getContentResolver().openOutputStream(target,"wt")){
                if(out==null)throw new IOException("Cannot open backup");
                snapshot(c,out,true);Ui.notifyUser("Folio backup exported");
            }catch(Exception e){Ui.notifyUser("Backup failed. Check available space.");}
        });
    }
    static void automatic(Reader r){
        if(!Ui.prefs().getBoolean("localBackup",true))return;
        r.notes.flush();Context c=r.getApplicationContext();
        NoteStore.IO.execute(()->{
            File dest=new File(c.getNoBackupFilesDir(),"folio-notes-backup.zip");
            if(System.currentTimeMillis()-dest.lastModified()<3600000)return;
            File temp=new File(dest.getPath()+".tmp");
            try{try(OutputStream out=new FileOutputStream(temp)){snapshot(c,out,false);}
                java.nio.file.Files.move(temp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            }catch(Exception e){android.util.Log.w("Folio","Local backup failed",e);}finally{temp.delete();}
        });
    }
    static void snapshot(Context c,OutputStream out,boolean books)throws Exception{
        try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(out))){
            for(String name:new String[]{"state","books","vocabulary","bookTrash"}){
                JSONObject data=new JSONObject();
                for(Map.Entry<String,?> entry:c.getSharedPreferences(name,0).getAll().entrySet()){
                    Object value=entry.getValue();if(value instanceof Set)value=new JSONArray((Collection<?>)value);
                    data.put(entry.getKey(),value);
                }
                zip.putNextEntry(new ZipEntry("preferences/"+name+".json"));zip.write(data.toString().getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            }
            File root=c.getFilesDir();File[] notes=new File(root,"notes").listFiles((d,n)->n.endsWith(".note"));
            if(notes!=null)for(File note:notes)add(zip,note,"notes/"+note.getName());
            File[] removed=new File(root,"notes/trash").listFiles((d,n)->n.endsWith(".note"));if(removed!=null)for(File note:removed)add(zip,note,"notes/trash/"+note.getName());
            Set<String> bookIds=new HashSet<>(c.getSharedPreferences("books",0).getAll().keySet());bookIds.addAll(c.getSharedPreferences("bookTrash",0).getAll().keySet());
            if(books)for(String id:bookIds)if(id.matches("[0-9a-fA-F-]{36}")){
                File book=new File(root,id);if(book.isFile())add(zip,book,"books/"+id+".txt");
            }
            zip.putNextEntry(new ZipEntry("README.txt"));zip.write(("Folio backup. Contains private notes, preferences and vocabulary"+(books?" and book text":"")+". Store securely. Restore/import is not yet supported automatically. Audio, voice models and dictionaries are not included.").getBytes(StandardCharsets.UTF_8));zip.closeEntry();
        }
    }
    static void add(ZipOutputStream zip,File file,String name)throws IOException{
        zip.putNextEntry(new ZipEntry(name));try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[32768];for(int n;(n=in.read(buf))!=-1;)zip.write(buf,0,n);}zip.closeEntry();
    }
}
