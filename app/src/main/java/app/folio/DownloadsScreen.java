package app.folio;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.lifecycle.*;
import androidx.work.*;
import java.util.*;
import static app.folio.Reader.*;

final class DownloadsScreen extends FolioScreen {
    final Reader r;
    final WorkManager manager;
    LiveData<List<WorkInfo>> data;
    androidx.lifecycle.Observer<List<WorkInfo>> observer;
    LinearLayout rows;
    ScrollView scroll;
    List<WorkInfo> latest=Collections.emptyList();
    int filter=0;
    TextView summary,activeTab,allTab,doneTab,mobileButton;
    boolean closed;
    DownloadsScreen(Reader r){super(r);this.r=r;manager=WorkManager.getInstance(r);}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(12),i.right+r.dp(18),i.bottom+r.dp(12));return in;
        });
        LinearLayout head=r.box(false);root.addView(head,-1,-2);
        TextView title=r.label(tr("Downloads","Descargas","Descărcări","Téléchargements"),26,INK,true);r.flex(head,title);
        head.addView(r.actionButton(tr("Back","Volver","Înapoi","Retour"),this::dismiss,false));
        TextView hint=r.label(tr("You can leave Folio while downloads run. Saved items appear in your library or My voices.","Puedes salir de Folio durante las descargas.","Poți închide Folio în timpul descărcărilor.","Vous pouvez quitter Folio pendant les téléchargements."),16,MUTED,false);
        r.pad(hint,0,12);root.addView(hint,-1,-2);
        root.addView(r.actionButton("Automatic voice downloads",this::voiceSettings,false),-1,-2);
        mobileButton=r.actionButton("Download queued voices using mobile data",()->new FolioSheet.Builder(r).setTitle("Use mobile data?").setMessage("Voice packs can use hundreds of MB or several GB. Allow queued default narrators to download over mobile data?").setPositiveButton("Download now",(d,i)->DownloadWork.mobileVoices(r)).setNegativeButton(Ui.s(R.string.ui_cancel),null).show(),true);root.addView(mobileButton,-1,-2);mobileButton.setVisibility(View.GONE);
        LinearLayout filters=r.box(false);root.addView(filters,-1,-2);
        summary=r.label("",15,INK,true);r.pad(summary,0,8);root.addView(summary,-1,-2);
        activeTab=r.actionButton("Active",()->{filter=0;render(latest);},false);r.flex(filters,activeTab);
        allTab=r.actionButton("All",()->{filter=1;render(latest);},false);r.flex(filters,allTab);
        doneTab=r.actionButton("Finished",()->{filter=2;render(latest);},false);r.flex(filters,doneTab);
        scroll=new ScrollView(r);rows=r.box(true);rows.setGravity(Gravity.TOP);scroll.addView(rows,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        data=manager.getWorkInfosByTagLiveData(DownloadWork.TAG);
        observer=this::render;data.observeForever(observer);
    }
    void voiceSettings(){
        LinearLayout panel=r.box(true);
        panel.addView(r.label(DownloadWork.startupVoiceStatus(r),15,MUTED,false),-1,-2);
        CheckBox automatic=new CheckBox(r);automatic.setText("Automatically download one English and one Spanish narrator");automatic.setChecked(DownloadWork.autoVoices());panel.addView(automatic,-1,-2);
        CheckBox wifi=new CheckBox(r);wifi.setText("Wi-Fi only for automatic voice downloads");wifi.setChecked(DownloadWork.autoWifi());panel.addView(wifi,-1,-2);
        panel.addView(r.label("Mobile data is allowed by default. Turning off Wi-Fi only also updates eligible queued voice jobs. Voice packs may use substantial data.",13,MUTED,false),-1,-2);
        new FolioSheet.Builder(r).setTitle("Voice download settings").setView(panel)
            .setPositiveButton("Save",(d,i)->{
                Ui.prefs().edit().putBoolean("autoPhoneVoices",automatic.isChecked()).putBoolean("autoVoiceWifiOnly",wifi.isChecked()).apply();
                if(!wifi.isChecked())DownloadWork.mobileVoices(r);else if(automatic.isChecked())DownloadWork.firstLanguage(r);
            }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void render(List<WorkInfo> jobs){
        if(closed||rows==null)return;
        latest=new ArrayList<>();if(jobs!=null)for(WorkInfo info:jobs)if(!DownloadWork.obsoleteVisual(info))latest.add(info);
        boolean blockedVoice=false;
        for(WorkInfo w:latest)if(!w.getState().isFinished()&&w.getState()!=WorkInfo.State.RUNNING&&DownloadWork.label(w,DownloadWork.ITEM).startsWith("voice:")&&DownloadWork.wifiOnly(w))blockedVoice=true;
        mobileButton.setVisibility(blockedVoice?View.VISIBLE:View.GONE);
        int running=0,queued=0,ready=0,failed=0;
        for(WorkInfo w:latest){if(w.getState()==WorkInfo.State.RUNNING)running++;else if(!w.getState().isFinished())queued++;else if(w.getState()==WorkInfo.State.SUCCEEDED)ready++;else failed++;}
        summary.setText(running+" downloading · "+queued+" queued\n"+ready+" completed · "+failed+" failed or cancelled");
        activeTab.setSelected(filter==0);allTab.setSelected(filter==1);doneTab.setSelected(filter==2);
        int oldScroll=scroll.getScrollY();rows.removeAllViews();
        if(latest.isEmpty()){rows.addView(r.label(tr("No downloads yet","Sin descargas","Nicio descărcare","Aucun téléchargement"),18,MUTED,false));return;}
        ArrayList<WorkInfo> sorted=new ArrayList<>(latest);
        sorted.sort(Comparator.comparingInt((WorkInfo w)->w.getState()==WorkInfo.State.RUNNING?0:w.getState().isFinished()?2:1).thenComparingLong(w->w.getState().isFinished()?-DownloadWork.submitted(w):DownloadWork.submitted(w)));
        Set<String> seen=new HashSet<>();
        for(WorkInfo w:sorted){
            String item=DownloadWork.label(w,DownloadWork.ITEM);
            if(!item.isEmpty()&&!seen.add(item))continue;
            if(filter==0&&w.getState().isFinished()||filter==2&&!w.getState().isFinished())continue;
            String title=DownloadWork.label(w,DownloadWork.TITLE);
            LinearLayout card=r.box(true);r.pad(card,14,12);card.setBackground(r.round(android.graphics.Color.WHITE,16));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=r.dp(10);rows.addView(card,lp);
            String kind=item.startsWith("voice:")?"Voice model":item.startsWith("book:")?"Book":item.startsWith("dictionary:")?"Dictionary":item.startsWith("visual:")?"Artwork / texture":item.startsWith("handwriting:")?"Handwriting model":item.startsWith("language:")?"Translation model":item.startsWith("sound:")?"Ambient sound":"Resource";
            card.addView(r.label(kind,12,MUTED,true));card.addView(r.label(title,19,INK,true));
            int p=w.getProgress().getInt("percent",-1);
            String state;
            switch(w.getState()){
                case RUNNING:state=p<0?tr("Downloading / preparing…","Descargando…","Se descarcă…","Téléchargement…"):p+"% downloaded";break;
                case SUCCEEDED:state=tr("Ready","Listo","Gata","Prêt");break;
                case FAILED:state=tr("Failed","Error","Eșuat","Échec");break;
                case CANCELLED:state=tr("Cancelled","Cancelado","Anulat","Annulé");break;
                default:state=DownloadWork.wifiOnly(w)?"Queued · requires Wi-Fi / unmetered network":w.getRunAttemptCount()>0?"Queued · retry scheduled":"Queued · waiting to start";
            }
            TextView status=r.label(state,16,MUTED,false);r.pad(status,0,8);card.addView(status);
            if(!w.getState().isFinished()){
                ProgressBar progress=new ProgressBar(r,null,android.R.attr.progressBarStyleHorizontal);
                progress.setMax(100);progress.setIndeterminate(p<0&&w.getState()==WorkInfo.State.RUNNING);if(p>=0)progress.setProgress(p);card.addView(progress,-1,r.dp(12));
                card.addView(r.actionButton(Ui.s(R.string.ui_cancel),()->DownloadWork.cancel(r,w),false),-1,-2);
            }else if(w.getState()==WorkInfo.State.SUCCEEDED){
                String key=w.getOutputData().getString("saved");
                if(key!=null&&!"voice".equals(key)&&r.n!=null&&r.n.books.contains(key)){
                    card.addView(r.actionButton(Ui.s(R.string.ui_open),()->{dismiss();if(r.onlineLibrary!=null&&r.onlineLibrary.isShowing())r.onlineLibrary.dismiss();if(r.discover!=null&&r.discover.isShowing())r.discover.dismiss();if(r.shelf!=null&&r.shelf.isShowing())r.shelf.dismiss();r.openReader();r.n.open(key);},true),-1,-2);
                }else if("visual".equals(key)){
                    card.addView(r.actionButton("Art & textures",()->{dismiss();r.visuals();},false),-1,-2);
                }else if("dictionary".equals(key)||"language".equals(key)||"handwriting".equals(key)){
                    card.addView(r.actionButton(tr("Language resources","Recursos de idiomas","Resurse lingvistice","Ressources linguistiques"),()->{dismiss();r.languageResources();},false),-1,-2);
                }else if("voice".equals(key)){
                    card.addView(r.actionButton(tr("My voices","Mis voces","Vocile mele","Mes voix"),()->{dismiss();r.voices();},false),-1,-2);
                }
            }else if(w.getState()==WorkInfo.State.FAILED||w.getState()==WorkInfo.State.CANCELLED){
                String reason=w.getOutputData().getString("error");if(reason!=null)card.addView(r.label(reason,14,MUTED,false));
                card.addView(r.actionButton(Ui.s(R.string.ui_retry),()->DownloadWork.retry(r,w),false),-1,-2);
            }
        }
        if(rows.getChildCount()==0)rows.addView(r.label(filter==0?"No active downloads.":filter==2?"No finished downloads.":"No downloads yet.",17,MUTED,false));
        scroll.post(()->scroll.scrollTo(0,oldScroll));
    }
    @Override public void dismiss(){closed=true;if(data!=null&&observer!=null)data.removeObserver(observer);super.dismiss();if(r.discover!=null&&r.discover.isShowing())for(Runnable repaint:r.discover.repaint.values())repaint.run();}
}
