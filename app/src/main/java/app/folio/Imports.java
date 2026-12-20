package app.folio;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static android.provider.DocumentsContract.Document.*;

final class Imports {
    static final AtomicBoolean active=new AtomicBoolean();
    static void prompt(Reader r){
        if(active.get()){Ui.notifyUser(Ui.s(R.string.ui_importing));return;}
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.import_files))
            .setMessage(Ui.s(R.string.setup)+"\n\nPDF · EPUB · TXT · DOCX · ODT · HTML · MD")
            .setPositiveButton(Ui.s(R.string.folder),(d,i)->choose(r,true))
            .setNeutralButton(Ui.s(R.string.files),(d,i)->choose(r,false))
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    static void choose(Reader r,boolean tree){
        Intent intent=new Intent(tree?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_OPEN_DOCUMENT);
        intent.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        if(!tree)intent.addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try{r.startActivityForResult(intent,tree?41:42);}
        catch(ActivityNotFoundException e){Ui.notifyUser(Ui.s(R.string.ui_could_not_open_this_document));}
    }
    final Context context;
    final SharedPreferences imported,books;
    final Handler main=new Handler(Looper.getMainLooper());
    volatile boolean canceled;
    int added,duplicates,errors;
    final ArrayList<String> failures=new ArrayList<>();
    void failed(String name,Throwable e){
        errors++;
        if(failures.size()<5)failures.add(name+": "+Documents.describe(e));
        android.util.Log.w("FolioImport","Batch import failed",e);
    }
    Imports(Context c){
        context=c.getApplicationContext();
        imported=context.getSharedPreferences("imports",0);
        books=context.getSharedPreferences("books",0);
    }
    String summary(){return Ui.format(R.string.summary,added,duplicates,errors);}
    static void start(Reader r,int request,Intent result){
        if(!active.compareAndSet(false,true)){Ui.notifyUser(Ui.s(R.string.ui_importing));return;}
        Imports job=new Imports(r);
        ImportScreen progress=new ImportScreen(r,true,()->job.canceled=true);progress.show();
        progress.update("Selected documents",0,"Finding books…",0,0);
        r.importProgress=progress;
        new Thread(()->{
            try{
                if(request==41)job.scan(result.getData(),progress);
                else{
                    ClipData clips=result.getClipData();
                    if(clips==null)job.single(result.getData(),progress);
                    else for(int i=0;i<clips.getItemCount() && !job.canceled;i++){
                        final int done=i,total=clips.getItemCount();job.main.post(()->progress.batchCount(done,total));
                        job.single(clips.getItemAt(i).getUri(),progress);
                    }
                }
            }catch(Exception e){job.errors++;}
            finally{
                active.set(false);
                job.main.post(()->{
                    String msg=job.added+job.duplicates+job.errors==0&&!job.canceled?Ui.s(R.string.empty):job.summary();
                    if(!job.failures.isEmpty())msg+="\n\n"+android.text.TextUtils.join("\n\n",job.failures);
                    if(r.isDestroyed()||r.isFinishing()){Ui.notifyUser(msg);return;}
                    progress.dismiss();r.importProgress=null;
                    new FolioSheet.Builder(r).setTitle(Ui.s(R.string.import_files)).setMessage(msg)
                        .setPositiveButton(Ui.s(R.string.ui_library),(d,i)->r.library())
                        .setNegativeButton(Ui.s(R.string.ui_done),null).show();
                });
            }
        },"Folio import").start();
    }
    void single(Uri uri,ImportScreen progress){
        try(Cursor c=context.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
            if(c==null||!c.moveToFirst()){file(uri,"Document",-1,progress);return;}
            String name=c.isNull(0)?"Document":c.getString(0);
            file(uri,name,c.isNull(1)?-1:c.getLong(1),progress);
        }catch(Exception e){failed("Document",e);}
    }
    void scan(Uri tree,ImportScreen progress){
        ArrayDeque<String> pending=new ArrayDeque<>();
        Set<String> visited=new HashSet<>();
        pending.add(DocumentsContract.getTreeDocumentId(tree));
        while(!pending.isEmpty()&&!canceled){
            String parent=pending.remove();
            if(!visited.add(parent))continue;
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);
            try(Cursor c=context.getContentResolver().query(children,new String[]{COLUMN_DOCUMENT_ID,COLUMN_DISPLAY_NAME,COLUMN_MIME_TYPE,COLUMN_SIZE},null,null,null)){
                if(c==null){errors++;continue;}
                while(!canceled && c.moveToNext()){
                    String id=c.getString(0),name=c.getString(1);
                    if(id==null||name==null||name.startsWith("."))continue;
                    if(MIME_TYPE_DIR.equals(c.getString(2)))pending.add(id);
                    else if(SetupRules.supported(name))file(DocumentsContract.buildDocumentUriUsingTree(tree,id),name,c.getLong(3),progress);
                }
            }catch(Exception e){errors++;}
        }
    }
    void file(Uri uri,String name,long size,ImportScreen progress){
        try{
            String path=DocumentsContract.isDocumentUri(context,uri)?uri.getAuthority()+"/"+DocumentsContract.getDocumentId(uri):uri.toString();
            String key=path+"#"+size,old=imported.getString(key,null);
            if(old!=null && books.contains(old) && new File(context.getFilesDir(),old).isFile()){duplicates++;return;}
            if(size>100*1024*1024)throw new IOException("Maximum file size is 100 MB");
            if(context.getFilesDir().getUsableSpace()<Math.max(0,size)+32000000){
                canceled=true;throw new IOException("Not enough free storage");
            }
            main.post(()->{if(progress.isShowing())progress.update(name,0,summary(),0,0);});
            String id=Documents.load(context,uri,(file,stage,message,done,total)->main.post(()->{if(progress.isShowing())progress.update(file,stage,message,done,total);}));
            imported.edit().putString(key,id).apply();
            added++;
        }catch(Exception | StackOverflowError e){failed(name,e);}
        catch(OutOfMemoryError e){canceled=true;failed(name,new IOException("Not enough memory to import this document"));}
    }
}
