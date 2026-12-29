package app.folio;

import android.content.*;
import android.net.Uri;
import java.util.concurrent.atomic.AtomicBoolean;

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
    static void start(Reader r,int request,Intent result){
        if(request==41){
            Uri tree=result.getData();
            if(tree==null)return;
            try{
                r.getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ImportWork.enqueueTree(r.getApplicationContext(),tree);
                Ui.notifyUser("Folder queued for background import.");
            }catch(SecurityException e){Ui.notifyUser("This folder cannot be accessed after closing the app. Choose another folder.");}
            return;
        }
        if(request==42){
            int queued=0,failed=0;
            ClipData clips=result.getClipData();
            int count=clips==null?1:clips.getItemCount();
            for(int i=0;i<count;i++){
                Uri uri=clips==null?result.getData():clips.getItemAt(i).getUri();
                if(uri==null){failed++;continue;}
                try{
                    r.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    ImportWork.enqueue(r.getApplicationContext(),uri,true);queued++;
                }catch(SecurityException e){failed++;}
            }
            String message=queued+" book"+(queued==1?"":"s")+" queued for background import.";
            if(failed>0)message+=" "+failed+" could not be queued; save those files on the device and select them again.";
            Ui.notifyUser(message);
            return;
        }
    }
}
