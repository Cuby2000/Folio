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
    static final int EXPORT=94, IMPORT=95;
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
    static void chooseRestore(Reader r){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip");
        try{r.startActivityForResult(intent,IMPORT);}catch(ActivityNotFoundException e){Ui.notifyUser("No file picker available");}
    }
    static void restore(Reader r,Uri uri){
        new FolioSheet.Builder(r).setTitle("Restore backup").setMessage("Import missing books, notes and vocabulary. Existing items are never overwritten. Settings and reading progress are restored only for newly imported books. Original PDFs and saved drawings are included when available. Audio and language packs are not included.")
            .setPositiveButton("Restore",(d,i)->{
                r.notes.flush();Context context=r.getApplicationContext();r.busy=true;
                NoteStore.IO.execute(()->{
                    String result;
                    try(InputStream in=context.getContentResolver().openInputStream(uri)){
                        if(in==null)throw new IOException("Cannot read backup");
                        result=merge(context,in);
                    }catch(Exception e){result="Restore stopped. Existing items were kept; any completed imports remain. "+(e instanceof IOException?e.getMessage():"Invalid backup");}
                    String message=result;r.runOnUiThread(()->{r.busy=false;if(r.isDestroyed())return;r.notes.reloadAfterRestore();r.show();Ui.notifyUser(message);});
                });
            }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    static String merge(Context c,InputStream input)throws Exception{
        File stage=java.nio.file.Files.createTempDirectory(c.getCacheDir().toPath(),"restore-").toFile();
        int books=0,notes=0,words=0;
        try{
            long total=0;Set<String> seen=new HashSet<>();byte[] buf=new byte[32768];
            try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(input))){
                for(ZipEntry z;(z=zip.getNextEntry())!=null;){
                    String name=z.getName();
                    boolean pdf=name.matches("originals/[0-9a-fA-F-]{36}\\.pdf");
                    boolean drawing=name.startsWith("ink/")&&InkStore.validName(name.substring(4));
                    boolean allowed=pdf||drawing||name.matches("preferences/(books|state|vocabulary|bookTrash)\\.json")||name.matches("books/[0-9a-fA-F-]{36}\\.txt")||name.matches("notes/(trash/)?[0-9a-fA-F-]{36}\\.note");
                    if(!allowed&&!(z.isDirectory()||name.equals("README.txt")))throw new IOException("Unexpected archive entry");
                    if(!seen.add(name)||seen.size()>20000)throw new IOException("Too many or duplicate files");
                    if(!allowed){long skipped=0;for(int n;(n=zip.read(buf))!=-1;){skipped+=n;total+=n;if(skipped>65536||total>1000000000L)throw new IOException("Invalid archive metadata");}continue;}
                    File file=new File(stage,name);file.getParentFile().mkdirs();long size=0;
                    try(OutputStream out=new FileOutputStream(file)){for(int n;(n=zip.read(buf))!=-1;){size+=n;total+=n;if(size>(drawing?512000L:pdf?100L*1024*1024:20000000L)||total>1000000000L)throw new IOException("Backup too large");out.write(buf,0,n);}}
                }
            }
            JSONObject titles=json(stage,"books"),state=json(stage,"state"),vocab=json(stage,"vocabulary");
            // Validate note records before touching live storage. Deleted notes are not resurrected.
            NoteStore imported=new NoteStore(stage);NoteStore.Result records=imported.load();if(records.damaged)throw new IOException("Damaged note records");
            SharedPreferences library=c.getSharedPreferences("books",0),prefs=c.getSharedPreferences("state",0),trash=c.getSharedPreferences("bookTrash",0);
            Set<String> added=new HashSet<>();
            for(Iterator<String> it=titles.keys();it.hasNext();){String id=it.next();if(!id.matches("[0-9a-fA-F-]{36}")||library.contains(id)||trash.contains(id))continue;
                File source=new File(stage,"books/"+id+".txt"),dest=new File(c.getFilesDir(),id);if(!source.isFile()||dest.exists())continue;
                String title=titles.getString(id);if(title.trim().isEmpty()||title.length()>10000)continue;
                String body=new String(java.nio.file.Files.readAllBytes(source.toPath()),StandardCharsets.UTF_8);if(body.trim().isEmpty()||body.length()>Documents.MAX)continue;
                java.nio.file.Files.move(source.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                if(!library.edit().putString(id,title).commit()){dest.delete();throw new IOException("Could not save library entry");}
                added.add(id);books++;
                File pdf=new File(stage,"originals/"+id+".pdf"),pdfDest=new File(c.getFilesDir(),"original-"+id+".pdf");
                if(pdf.isFile()&&!pdfDest.exists()&&pdfHeader(pdf))java.nio.file.Files.move(pdf.toPath(),pdfDest.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            }
            SharedPreferences.Editor settings=prefs.edit();
            for(String id:added){
                putIfMissing(settings,prefs,state,id);
                for(String prefix:new String[]{"count.","recent.","rate.","lang.","base.","star.","done.","marks.","family.","readingHistory.","pdfHistory.","pdfPage."})putIfMissing(settings,prefs,state,prefix+id);
            }
            settings.commit();
            NoteStore live=new NoteStore(c.getFilesDir());
            Set<String> existing=new HashSet<>();for(NoteStore.Entry e:live.load().entries)existing.add(e.key());for(NoteStore.Entry e:live.removed())existing.add(e.key());
            for(NoteStore.Entry e:records.entries)if(existing.add(e.key())&&!new File(c.getFilesDir(),"notes/"+e.key()+".note").exists()){live.save(e);notes++;}
            int drawings=0;File[] ink=new File(stage,"ink").listFiles();
            if(ink!=null)for(File record:ink){String key=record.getName();if(!InkStore.validName(key))continue;String book=key.split("_")[0];if(!library.contains(book)&&!Narrator.SAMPLE.equals(book))continue;File dest=InkStore.file(c.getFilesDir(),key);if(dest.exists()||InkStore.pending.containsKey(dest.getAbsolutePath()))continue;try{List<InkStore.Stroke> strokes=InkStore.read(record);if(!strokes.isEmpty()){InkStore.write(c.getFilesDir(),key,strokes);drawings++;}}catch(IOException ignored){}}
            SharedPreferences vocabulary=c.getSharedPreferences("vocabulary",0);SharedPreferences.Editor ve=vocabulary.edit();
            for(Iterator<String> it=vocab.keys();it.hasNext();){String key=it.next();if(vocabulary.contains(key))continue;Object raw=vocab.get(key);if(!(raw instanceof String)||((String)raw).length()>100000)continue;
                try{JSONObject entry=new JSONObject((String)raw);if(!Languages.dictionarySupported(entry.getString("lang"))||entry.getString("word").isEmpty()||entry.getString("definition").isEmpty())continue;ve.putString(key,(String)raw);words++;}catch(JSONException ignored){}
            }
            ve.commit();return "Restored "+books+" books, "+notes+" notes and "+words+" saved words and "+drawings+" drawings. Existing items unchanged.";
        }finally{delete(stage);}
    }
    static boolean pdfHeader(File file)throws IOException{try(InputStream in=new FileInputStream(file)){byte[] header=new byte[5];return in.read(header)==5&&"%PDF-".equals(new String(header,StandardCharsets.US_ASCII));}}
    static JSONObject json(File stage,String name)throws Exception{
        File f=new File(stage,"preferences/"+name+".json");return f.isFile()?new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8)):new JSONObject();
    }
    static void putIfMissing(SharedPreferences.Editor out,SharedPreferences existing,JSONObject json,String key){
        if(existing.contains(key)||!json.has(key))return;Object value=json.opt(key);
        // Require known types and bounded values; malformed archives cannot poison preferences.
        if(key.startsWith("rate.")){if(value instanceof Number){float rate=((Number)value).floatValue();if(Float.isFinite(rate)&&rate>=0.25f&&rate<=4f)out.putFloat(key,rate);}}
        else if(key.startsWith("recent.")){if(value instanceof Number)out.putLong(key,Math.max(0,((Number)value).longValue()));}
        else if(key.startsWith("readingHistory.")||key.startsWith("pdfHistory.")){if(value instanceof String)out.putString(key,PositionHistory.encode(PositionHistory.decode((String)value,4000001)));}
        else if(key.startsWith("pdfPage.")||key.startsWith("count.")||key.matches("[0-9a-fA-F-]{36}")){if(value instanceof Number){int n=((Number)value).intValue();if(n>=0&&n<=4000000)out.putInt(key,n);}}
        else if(key.startsWith("star.")||key.startsWith("done.")){if(value instanceof Boolean)out.putBoolean(key,(Boolean)value);}
        else if(key.startsWith("marks.")){if(value instanceof JSONArray){Set<String> set=new HashSet<>();JSONArray a=(JSONArray)value;for(int i=0;i<Math.min(a.length(),10000);i++){String mark=a.optString(i);if(mark.matches("[0-9]{1,7}"))set.add(mark);}out.putStringSet(key,set);}}
        else if(key.startsWith("family.")){if(value instanceof String&&(((String)value).matches("[0-9a-fA-F-]{36}")||Narrator.SAMPLE.equals(value)))out.putString(key,(String)value);}
        else if(key.startsWith("lang.")){if(value instanceof String&&((String)value).matches("[A-Za-z]{0,3}(-[A-Za-z0-9]{1,8})*"))out.putString(key,(String)value);}
        else if(key.startsWith("base.")&&value instanceof String&&((String)value).length()<10000)out.putString(key,(String)value);
    }
    static void delete(File f){File[] children=f.listFiles();if(children!=null)for(File child:children)delete(child);f.delete();}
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
            File[] ink=new File(root,"ink").listFiles((d,n)->InkStore.validName(n));if(ink!=null)for(File drawing:ink)add(zip,drawing,"ink/"+drawing.getName());
            Set<String> bookIds=new HashSet<>(c.getSharedPreferences("books",0).getAll().keySet());bookIds.addAll(c.getSharedPreferences("bookTrash",0).getAll().keySet());
            if(books)for(String id:bookIds)if(id.matches("[0-9a-fA-F-]{36}")){
                File book=new File(root,id);if(book.isFile())add(zip,book,"books/"+id+".txt");
                File original=new File(root,"original-"+id+".pdf");if(original.isFile())add(zip,original,"originals/"+id+".pdf");
            }
            zip.putNextEntry(new ZipEntry("README.txt"));zip.write(("Folio backup. Contains private notes, drawings, preferences and vocabulary"+(books?" and book text / original PDFs":"")+". Store securely. Use More → Restore backup to import missing books, notes and vocabulary. Audio, voice models and dictionaries are not included.").getBytes(StandardCharsets.UTF_8));zip.closeEntry();
        }
    }
    static void add(ZipOutputStream zip,File file,String name)throws IOException{
        zip.putNextEntry(new ZipEntry(name));try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[32768];for(int n;(n=in.read(buf))!=-1;)zip.write(buf,0,n);}zip.closeEntry();
    }
}
