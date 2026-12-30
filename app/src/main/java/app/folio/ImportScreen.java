package app.folio;

import android.os.Bundle;
import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;
import static app.folio.Reader.*;

/** Import progress is based on completed work, not a simulated countdown. */
final class ImportScreen extends FolioScreen {
    final Reader r;
    final boolean batch;
    final Runnable cancel;
    final Runnable background;
    TextView file,detail,stepLabel,stop,heading,note,notificationSettings;
    ProgressBar bar,batchBar;
    TextView[] steps=new TextView[4];
    boolean stopping;
    int stage=-1;
    Icons book;
    ActivityPulse importPulse;
    android.animation.ObjectAnimator bookMotion;
    ImportScreen(Reader r,boolean batch,Runnable cancel){this(r,batch,cancel,null);}
    ImportScreen(Reader r,boolean batch,Runnable cancel,Runnable background){super(r);this.r=r;this.batch=batch;this.cancel=cancel;this.background=background;setCancelable(false);setCanceledOnTouchOutside(false);}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView scroll=new ScrollView(r);scroll.setFillViewport(true);scroll.setBackground(GlassUI.backdrop(r));
        LinearLayout root=r.box(true);root.setGravity(Gravity.CENTER);r.pad(root,24,24);scroll.addView(root,-1,-2);
        book=new Icons(r,"Book",GlassUI.accent());book.setFocusable(false);book.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        book.setBackground(r.round(GlassUI.tint(),30));root.addView(book,r.dp(84),r.dp(84));
        root.addView(new Space(r),1,r.dp(20));
        heading=r.label(batch?"Importing your books":"Importing your book",27,INK,true);heading.setTypeface(r.display);heading.setGravity(Gravity.CENTER);root.addView(heading,-1,-2);
        file=r.label(Ui.t("Preparing document…"),15,MUTED,false);file.setGravity(Gravity.CENTER);file.setMaxLines(2);file.setEllipsize(android.text.TextUtils.TruncateAt.END);r.pad(file,0,10);root.addView(file,-1,-2);
        LinearLayout card=r.box(true);GlassUI.raised(r,card,22);r.pad(card,16,16);root.addView(card,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout stageRow=r.box(false);stageRow.setGravity(Gravity.CENTER_VERTICAL);card.addView(stageRow,-1,-2);
        stepLabel=r.label("",17,INK,true);r.flex(stageRow,stepLabel);importPulse=new ActivityPulse(r);stageRow.addView(importPulse,r.dp(34),r.dp(20));importPulse.active(true);
        bar=new ProgressBar(r,null,android.R.attr.progressBarStyleHorizontal);bar.setProgressTintList(ColorStateList.valueOf(GlassUI.accent()));bar.setIndeterminateTintList(ColorStateList.valueOf(GlassUI.accent()));bar.setContentDescription("Import stage progress");card.addView(bar,-1,r.dp(18));
        detail=r.label("",13,MUTED,false);card.addView(detail,-1,-2);
        String[] labels={"Read file","Extract text","Save book and cover",background!=null||batch?"Finish import":"Find chapters and open book"};
        for(int i=0;i<labels.length;i++){steps[i]=r.label(labels[i],14,MUTED,false);r.pad(steps[i],0,7);card.addView(steps[i],-1,-2);}
        if(batch){batchBar=new ProgressBar(r,null,android.R.attr.progressBarStyleHorizontal);batchBar.setProgressTintList(ColorStateList.valueOf(GlassUI.accent()));batchBar.setVisibility(View.GONE);card.addView(batchBar,-1,r.dp(12));}
        note=r.label(Ui.t("Everything is processed on your device. Larger books may take longer."),13,MUTED,false);note.setGravity(Gravity.CENTER);r.pad(note,0,16);root.addView(note,-1,-2);
        if(background!=null){
            notificationSettings=r.actionButton(Ui.t("Notification settings"),()->{
                try{r.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,r.getPackageName()));}
                catch(android.content.ActivityNotFoundException e){Ui.notifyUser("Open Android settings to enable notifications for Folio.");}
            },false);
            root.addView(notificationSettings,-1,-2);
            root.addView(r.actionButton(Ui.t("Continue in background"),background,false),-1,-2);notificationStatus();
        }
        if(cancel!=null){stop=r.actionButton(Ui.t("Stop after current book"),()->{if(!stopping){stopping=true;cancel.run();stop.setEnabled(false);stop.setText(Ui.t("Finishing current book…"));}},false);root.addView(stop,-1,-2);}
        setContentView(scroll);update("Preparing document…",0,"Opening file…",0,0);
    }
    @Override protected void onStart(){
        super.onStart();
        if(book!=null&&FolioMotion.enabled()){
            bookMotion=android.animation.ObjectAnimator.ofFloat(book,"translationY",0,-r.dp(5),0);
            bookMotion.setDuration(1800);bookMotion.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            bookMotion.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());bookMotion.start();
        }
    }
    @Override protected void onStop(){
        if(bookMotion!=null){bookMotion.cancel();bookMotion=null;}
        if(book!=null)book.setTranslationY(0);
        super.onStop();
    }
    void update(String name,int next,String message,long done,long total){
        if(!isShowing()||file==null)return;
        int previous=stage;stage=Math.max(0,Math.min(3,next));file.setText(name);
        if(previous!=stage){bar.setProgress(0,false);FolioMotion.enter(steps[stage],r.dp(4),0);}
        stepLabel.setText(Ui.t("Step ")+(stage+1)+" of 4");detail.setText(message);
        if(total>0){bar.setIndeterminate(false);bar.setMax(1000);FolioMotion.progress(bar,(int)Math.max(0,Math.min(1000,1000.0*done/total)));}else bar.setIndeterminate(true);
        String[] labels={"Read file","Extract text","Save book and cover",background!=null||batch?"Finish import":"Find chapters and open book"};
        for(int i=0;i<4;i++){steps[i].setText((i<stage?"✓  ":i==stage?"●  ":"○  ")+labels[i]);steps[i].setTextColor(i==stage?GlassUI.accent():i<stage?INK:MUTED);}
    }
    void notificationStatus(){
        if(note==null||background==null)return;
        android.app.NotificationManager manager=r.getSystemService(android.app.NotificationManager.class);
        android.app.NotificationChannel channel=manager.getNotificationChannel("folio_imports");
        boolean enabled=manager.areNotificationsEnabled()&&(channel==null||channel.getImportance()!=android.app.NotificationManager.IMPORTANCE_NONE);
        if(notificationSettings!=null)notificationSettings.setVisibility(enabled?View.GONE:View.VISIBLE);
        note.setText(enabled?Ui.t("Everything is processed on your device. You can leave Folio while the import continues."):
            Ui.t("Notifications are off. Import progress is still available here. Enable notifications in Android settings to see it outside Folio."));
    }
    void batchCount(int done,int total){
        if(batchBar==null||total<=0)return;batchBar.setVisibility(View.VISIBLE);batchBar.setMax(total);FolioMotion.progress(batchBar,done);heading.setText(Ui.t("Importing books · ")+done+" / "+total);
    }
}
