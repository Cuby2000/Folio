package app.folio;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

import static app.folio.Reader.*;

/** Explicit, read-only scan of the primary shared Download directory. No network calls. */
final class DownloadScanner extends FolioScreen {
    static final int ACCESS=43, LEGACY=44;
    private final Reader r;
    private final File root;
    private final ArrayList<File> found=new ArrayList<>();
    private final LinkedHashSet<File> selected=new LinkedHashSet<>();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final android.content.SharedPreferences imported,books;
    private LinearLayout rows;
    private TextView status,importButton;
    private EditText search;
    private volatile boolean closed,importing,cancelImport;
    private boolean scanned;
    private int known;
    static boolean permitted(Reader r){
        if(Build.VERSION.SDK_INT>=30)return Environment.isExternalStorageManager();
        return r.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;
    }
    static void launch(Reader r){
        if(r.n==null||r.busy||r.n.loading||r.n.making||Imports.active.get())return;
        if(permitted(r)){new DownloadScanner(r).show();return;}
        new FolioSheet.Builder(r).setTitle("Scan phone downloads")
            .setMessage("Find PDFs, EPUBs and other supported documents without choosing files one at a time. Android requires a one-time storage permission for scanning the Downloads folder. This permission allows broader file access, but Folio's scanner reads only Downloads. Nothing is uploaded. You choose what to import.")
            .setPositiveButton("Allow & scan",(d,i)->{
                try{
                    if(Build.VERSION.SDK_INT>=30)r.startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+r.getPackageName())),ACCESS);
                    else r.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},LEGACY);
                }catch(ActivityNotFoundException e){Ui.notifyUser("Storage permission unavailable. Choose files or a folder instead.");Imports.prompt(r);}
            })
            .setNeutralButton("Choose files / folder",(d,i)->Imports.prompt(r))
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    @SuppressWarnings("deprecation")
    DownloadScanner(Reader r){
        super(r);this.r=r;root=Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        imported=r.getSharedPreferences("imports",0);books=r.getSharedPreferences("books",0);
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout layout=r.box(true);layout.setBackground(GlassUI.backdrop(r));r.pad(layout,16,12);
        if(Build.VERSION.SDK_INT>=35)layout.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left+r.dp(16),i.top+r.dp(12),i.right+r.dp(16),i.bottom+r.dp(12));return in;});
        LinearLayout header=r.box(false);layout.addView(header,-1,-2);
        TextView title=r.label("Scan downloads",26,INK,true);title.setTypeface(r.display);r.flex(header,title);header.addView(r.actionButton("Back",this::dismiss,false));
        status=r.label("Looking for documents…",15,MUTED,false);r.pad(status,2,12);layout.addView(status,-1,-2);
        search=Controls.input(r);search.setHint("Search filenames");search.setSingleLine(true);layout.addView(search,-1,-2);
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){}public void afterTextChanged(android.text.Editable e){if(scanned&&!importing)render();}});
        LinearLayout controls=r.box(false);layout.addView(controls,-1,-2);
        r.flex(controls,r.actionButton("Select visible",()->{selected.addAll(visible());render();},false));
        r.flex(controls,r.actionButton("Clear",()->{selected.clear();render();},false));
        ScrollView scroll=new ScrollView(r);rows=r.box(true);scroll.addView(rows,-1,-2);layout.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        importButton=r.actionButton("Import selected",this::importSelected,true);layout.addView(importButton,-1,-2);importButton.setEnabled(false);
        layout.addView(r.actionButton("Scan another folder / choose files",()->{dismiss();Imports.prompt(r);},false),-1,-2);
        setContentView(layout);layout.setFocusableInTouchMode(true);layout.requestFocus();scan();
    }
    private String key(File f){return "download-scan:"+f.getAbsolutePath()+"#"+f.length()+"#"+f.lastModified();}
    private boolean known(File f){
        String id=imported.getString(key(f),null);
        return id!=null&&(books.contains(id)||r.getSharedPreferences("bookTrash",0).contains(id))&&new File(r.getFilesDir(),id).isFile();
    }
    private void scan(){
        new Thread(()->{
            ArrayList<File> result=new ArrayList<>();int duplicates=0;String error="";boolean capped=false;
            try{
                if(!permitted(r))throw new IOException("Storage permission not granted");
                String boundary=root.getCanonicalPath()+File.separator;
                ArrayDeque<File> dirs=new ArrayDeque<>();dirs.add(root);
                Set<String> visited=new HashSet<>();int inspected=0;
                while(!dirs.isEmpty()&&!closed){
                    if(inspected>=30000||result.size()>=1500){capped=true;break;}
                    File dir=dirs.removeFirst();if(!visited.add(dir.getCanonicalPath()))continue;
                    File[] children=dir.listFiles();if(children==null){if(dir.equals(root))throw new IOException("Cannot read Downloads");continue;}
                    for(File item:children){
                        if(closed)break;if(++inspected>30000||result.size()>=1500){capped=true;break;}
                        if(item.getName().startsWith("."))continue;
                        File canonical=item.getCanonicalFile();
                        if(!canonical.getPath().startsWith(boundary))continue;
                        if(canonical.isDirectory())dirs.addLast(canonical);
                        else if(canonical.isFile()&&SetupRules.supported(canonical.getName())){
                            if(known(canonical))duplicates++;else result.add(canonical);
                        }
                    }
                }
                result.sort(Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName,String.CASE_INSENSITIVE_ORDER));
            }catch(Exception e){error=e.getMessage()==null?"Could not scan Downloads":e.getMessage();}
            final String problem=error;final int skipped=duplicates;final boolean limited=capped;
            main.post(()->{
                if(closed)return;scanned=true;known=skipped;found.clear();found.addAll(result);
                render();if(!problem.isEmpty())status.setText(problem+"\nChoose files / folder instead.");
                else if(limited)status.append("\nScan limit reached. Import these files or choose a subfolder.");
            });
        },"Folio scan downloads").start();
    }
    private ArrayList<File> visible(){
        ArrayList<File> result=new ArrayList<>();
        if(!scanned)return result;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(File f:found)if(f.getName().toLowerCase(Locale.ROOT).contains(q))result.add(f);
        return result;
    }
    private void render(){
        if(!scanned||importing||closed)return;rows.removeAllViews();
        ArrayList<File> shown=visible();
        status.setText(found.size()+" new documents · "+known+" already imported\n"+selected.size()+" selected"+(shown.size()!=found.size()?" · "+shown.size()+" matching":""));
        int count=0;
        for(File file:shown){
            if(count++>=300){TextView hint=r.label("Showing 300 files. Search to narrow the list, or Select visible to include all matches.",14,MUTED,false);rows.addView(hint);break;}
            CheckBox check=new CheckBox(r);check.setTextColor(INK);check.setTextSize(15);check.setMinHeight(r.dp(52));check.setText(file.getName()+"\n"+Reader.mb(file.length()));check.setChecked(selected.contains(file));
            check.setOnCheckedChangeListener((button,on)->{if(on)selected.add(file);else selected.remove(file);importButton.setText("Import "+selected.size()+" selected");importButton.setEnabled(!selected.isEmpty());status.setText(found.size()+" new documents · "+known+" already imported\n"+selected.size()+" selected");});rows.addView(check,-1,-2);
        }
        if(found.isEmpty())rows.addView(r.label("No new supported documents in Downloads.",16,MUTED,false));
        importButton.setText("Import "+selected.size()+" selected");importButton.setEnabled(!selected.isEmpty());
    }
    private void importSelected(){
        if(closed||importing||selected.isEmpty())return;
        if(!permitted(r)){status.setText("Storage access revoked. Reopen Scan downloads.");return;}
        if(!Imports.active.compareAndSet(false,true)){Ui.notifyUser("An import is already running.");return;}
        importing=true;importButton.setEnabled(false);search.setEnabled(false);
        ArrayList<File> list=new ArrayList<>(selected);cancelImport=false;
        ImportScreen progress=new ImportScreen(r,true,()->cancelImport=true);r.importProgress=progress;progress.show();
        new Thread(()->{
            int added=0,skipped=0,failed=0;ArrayList<File> done=new ArrayList<>();
            try{
                String boundary=root.getCanonicalPath()+File.separator;
                for(File file:list){
                    if(closed||cancelImport)break;
                    try{
                        if(!permitted(r)||!file.getCanonicalPath().startsWith(boundary)||!file.isFile()||!SetupRules.supported(file.getName())){failed++;continue;}
                        if(known(file)){skipped++;done.add(file);continue;}
                        if(file.length()>Documents.MAX_PDF_BYTES||r.getFilesDir().getUsableSpace()<file.length()+32000000L){failed++;continue;}
                        final String message="Importing "+(added+skipped+failed+1)+"/"+list.size()+"\n"+file.getName();
                        final int completed=added+skipped+failed;
                        main.post(()->{if(!closed){status.setText(message);progress.batchCount(completed,list.size());progress.update(file.getName(),0,"Opening file…",0,0);}});
                        String id=Documents.load(r.getApplicationContext(),Uri.fromFile(file),(name,stage,detail,processed,total)->main.post(()->{if(progress.isShowing())progress.update(name,stage,detail,processed,total);}));
                        imported.edit().putString(key(file),id).apply();done.add(file);added++;
                    }catch(Exception e){failed++;}
                }
            }catch(Exception e){failed++;}
            finally{
                Imports.active.set(false);final int a=added,k=skipped,f=failed;
                main.post(()->{
                    progress.dismiss();if(r.importProgress==progress)r.importProgress=null;
                    String report=a+" imported · "+k+" already imported · "+f+" failed";
                    if(closed){Ui.notifyUser(report);return;}
                    importing=false;found.removeAll(done);selected.removeAll(done);known+=done.size();search.setEnabled(true);render();status.setText(report+"\n"+found.size()+" documents remain");
                    if(a>0)new FolioSheet.Builder(r).setTitle("Import complete").setMessage(report).setPositiveButton("My library",(d,i)->{dismiss();if(r.shelf!=null&&r.shelf.isShowing())r.shelf.dismiss();r.library();}).setNegativeButton("Done",null).show();
                });
            }
        },"Folio import downloads").start();
    }
    @Override public void dismiss(){closed=true;super.dismiss();}
}
