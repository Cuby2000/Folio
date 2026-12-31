package app.folio;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class ReaderTest {
    private Reader reader;
    private Narrator service;

    @Before public void setup(){
        android.app.Application app=RuntimeEnvironment.getApplication();
        if(!androidx.work.WorkManager.isInitialized())androidx.work.WorkManager.initialize(app,new androidx.work.Configuration.Builder().build());
        service=Robolectric.buildService(Narrator.class).get();
        service.prefs=app.getSharedPreferences("state",Context.MODE_PRIVATE);
        service.books=app.getSharedPreferences("books",Context.MODE_PRIVATE);
        service.id=Narrator.SAMPLE;
        service.title="The lighthouse";
        service.lines=Passages.split(Cast.EN_TEXT);
        service.speaker=200;service.layout="sample";service.speed=1f;
        service.neural=new Neural(app,service.main);
        service.prefs.edit().putString("lang."+service.id,"en").apply();
        Shadows.shadowOf(app).setComponentNameAndServiceForBindService(
            new android.content.ComponentName(app,Narrator.class),service.onBind(null));
        reader=Robolectric.buildActivity(Reader.class).setup().get();
    }
    @After public void cleanup(){if(service!=null)service.worker.shutdownNow();}
    static TextView find(View root,String text){
        if(root instanceof TextView&&text.contentEquals(((TextView)root).getText()))return (TextView)root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                TextView child=find(group.getChildAt(i),text);
                if(child!=null)return child;
            }
        }
        return null;
    }
    private Intent launch(){
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    }
    @Test public void bibleBrowserOpensBooksBeforeChapters(){
        reader.n=service;
        String raw="Geneza\n\nCAP I\n\nTextul genezei.\n\nCAP II\n\nTextul continuă.\n\nIeșirea\n\nCAP I\n\nTextul ieșirii.";
        service.lines=Passages.split(raw);
        service.chapters=Chapters.scan(raw,service.lines);
        service.pos=7;
        ChapterBrowser browser=new ChapterBrowser(reader,service.chapters);
        browser.show();
        ListView list=browser.getWindow().getDecorView().findViewWithTag("chapter-results");
        ListAdapter rows=list.getAdapter();
        assertEquals(2,rows.getCount());
        View first=rows.getView(0,null,list);
        assertTrue(find(first,"Facerea  ›").performClick());
        assertEquals(2,rows.getCount());
        assertNotNull(find(rows.getView(1,null,list),"Chapter 2"));
        browser.onBackPressed();
        assertEquals(2,rows.getCount());
        assertNotNull(find(rows.getView(0,null,list),"Facerea  ›"));
        browser.dismiss();
    }

    @Test public void outlinePreferenceIsPerBook(){
        reader.n=service;
        String raw="Unit I\n\nChapter 1\n\n1.1 Subtopic\n\nChapter 2";
        service.lines=Passages.split(raw);
        service.chapters=Chapters.scan(raw,service.lines);
        ChapterBrowser browser=new ChapterBrowser(reader,service.chapters);
        browser.show();
        CheckBox tree=(CheckBox)find(browser.getWindow().getDecorView(),"Outline");
        assertTrue(tree.isChecked());
        tree.performClick();browser.dismiss();
        assertFalse(service.prefs.getBoolean("chapterTree."+service.id,true));
        ChapterBrowser again=new ChapterBrowser(reader,service.chapters);
        again.show();
        assertFalse(((CheckBox)find(again.getWindow().getDecorView(),"Outline")).isChecked());
        again.dismiss();
        service.id="second-book";
        ChapterBrowser second=new ChapterBrowser(reader,service.chapters);
        second.show();
        assertTrue(((CheckBox)find(second.getWindow().getDecorView(),"Outline")).isChecked());
        second.dismiss();
    }
    @Test public void importedHeadingsKeepTheirText(){
        String html="<h1>Planets</h1><p>Our solar system.</p><h2>Red planet</h2><p>Mars.</p>";
        Map<String,Integer> hints=new HashMap<>();
        String text=Documents.html(html,hints);
        assertEquals(Documents.html(html),text);
        List<Chapters.Entry> entries=Chapters.scan(text,Passages.split(text),hints);
        assertEquals(2,entries.size());
        assertTrue(entries.get(0).level<entries.get(1).level);
    }
    private androidx.work.WorkInfo importInfo(UUID id,androidx.work.WorkInfo.State state,androidx.work.Data output,androidx.work.Data progress){
        return new androidx.work.WorkInfo(id,state,Collections.singleton("folio-import-session-test"),output,progress);
    }
    @Test public void backgroundImportDisplaysRealProgressAndCanBeReopened(){
        reader.importJobs.close();
        Ui.prefs().edit().putBoolean("reduceMotion",true).apply();
        android.app.NotificationManager notifications=reader.getSystemService(android.app.NotificationManager.class);
        Shadows.shadowOf(notifications).setNotificationsEnabled(false);
        ImportProgress view=new ImportProgress(reader);
        view.session="folio-import-session-test";view.expected=1;
        UUID id=UUID.randomUUID();
        androidx.work.Data progress=new androidx.work.Data.Builder().putString("name","Scanned Bible.pdf")
            .putString("detail","Recognizing text on page 18 / 200").putInt("stage",1).putLong("done",18).putLong("total",200).build();
        view.latest=Collections.singletonList(importInfo(id,androidx.work.WorkInfo.State.RUNNING,androidx.work.Data.EMPTY,progress));
        view.render();
        assertNotNull(view.screen);assertTrue(view.screen.isShowing());
        assertEquals("Scanned Bible.pdf",view.screen.file.getText().toString());
        assertEquals("Recognizing text on page 18 / 200",view.screen.detail.getText().toString());
        assertEquals(90,view.screen.bar.getProgress());
        assertTrue(view.screen.note.getText().toString().contains("Notifications are off"));
        assertEquals(View.VISIBLE,view.screen.notificationSettings.getVisibility());
        view.screen.background.run();
        assertTrue(view.hidden);assertNull(view.screen);
        view.resume();assertTrue(view.screen.isShowing());
        assertEquals("Recognizing text on page 18 / 200",view.screen.detail.getText().toString());
        view.close();Shadows.shadowOf(notifications).setNotificationsEnabled(true);Ui.prefs().edit().remove("reduceMotion").apply();
    }
    @Test public void backgroundImportShowsFailureWithoutNotification(){
        reader.importJobs.close();
        ImportProgress view=new ImportProgress(reader);
        view.session="folio-import-session-test";view.expected=1;
        androidx.work.Data output=new androidx.work.Data.Builder().putString("error","Not enough free storage").build();
        view.latest=Collections.singletonList(importInfo(UUID.randomUUID(),androidx.work.WorkInfo.State.SUCCEEDED,output,androidx.work.Data.EMPTY));
        view.render();
        Dialog result=ShadowDialog.getLatestDialog();
        assertNotNull(find(result.getWindow().getDecorView(),"Import could not finish"));
        assertNotNull(find(result.getWindow().getDecorView(),"Not enough free storage"));
        result.dismiss();view.resume();
        assertSame(result,ShadowDialog.getLatestDialog());
        assertFalse(result.isShowing());view.close();
    }
    @Test public void importDoesNotFinishBeforeAllQueuedJobsAppear(){
        reader.importJobs.close();
        ImportProgress view=new ImportProgress(reader);
        view.session="folio-import-session-test";view.expected=2;view.batch=true;
        view.latest=Collections.singletonList(importInfo(UUID.randomUUID(),androidx.work.WorkInfo.State.SUCCEEDED,androidx.work.Data.EMPTY,androidx.work.Data.EMPTY));
        view.render();
        assertNotNull(view.screen);assertTrue(view.screen.isShowing());
        assertEquals("Waiting for import to start…",view.screen.detail.getText().toString());
        view.close();
    }
    @Test public void visibleSingleImportOpensTheFinishedBook() throws Exception {
        reader.importJobs.close();reader.n=service;
        String book=Documents.save(reader,"Imported","A page of imported text.");
        ImportProgress view=new ImportProgress(reader);
        view.session="folio-import-session-test";view.expected=1;
        UUID job=UUID.randomUUID();
        view.latest=Collections.singletonList(importInfo(job,androidx.work.WorkInfo.State.RUNNING,androidx.work.Data.EMPTY,androidx.work.Data.EMPTY));
        view.render();assertTrue(view.screen.isShowing());
        androidx.work.Data output=new androidx.work.Data.Builder().putString("book",book).build();
        view.latest=Collections.singletonList(importInfo(job,androidx.work.WorkInfo.State.SUCCEEDED,output,androidx.work.Data.EMPTY));
        view.render();
        assertEquals(book,reader.importingBookId);
        assertTrue(reader.importProgress.isShowing());
        assertEquals("Finding chapters and opening book…",reader.importProgress.detail.getText().toString());
        reader.importProgress.dismiss();reader.importProgress=null;view.close();
    }
    @Test public void firstLaunchAsksOnce(){
        reader.onNewIntent(launch());
        assertTrue(reader.setupScreen.isShowing());
        assertNull(reader.shelf);
        reader.setupScreen.selected="en";
        reader.setupScreen.finishSetup();
        assertEquals("en",Ui.prefs().getString("mainLanguage",""));
        assertTrue(Ui.prefs().getBoolean("languageSetupComplete",false));
        Reader reopened=Robolectric.buildActivity(Reader.class,launch()).setup().get();
        assertNull(reopened.setupScreen);
        assertTrue(reopened.shelf.isShowing());
    }
    @Test public void libraryWaitsForLastBookAndReopens(){
        Ui.prefs().edit().putBoolean("languageSetupComplete",true).apply();
        service.loading=true;
        reader.onNewIntent(launch());
        assertNull(reader.shelf);
        service.id=UUID.randomUUID().toString();
        service.books.edit().putString(service.id,"Zebra").apply();
        service.prefs.edit().putLong("recent.sample",5000).putInt(service.id,2).apply();
        service.pos=2;
        service.loading=false;
        reader.show();
        assertTrue(reader.shelf.isShowing());
        View library=reader.shelf.getWindow().getDecorView();
        assertNotNull(find(library,"Last read"));
        View title=find(library,"Zebra");
        while(!title.isClickable())title=(View)title.getParent();
        title.performClick();
        assertFalse(reader.shelf.isShowing());
        assertEquals(2,service.pos);
        reader.onNewIntent(launch());
        assertTrue(reader.shelf.isShowing());
        assertNull(reader.setupScreen);
    }
    @Test public void backgroundReturnAndCancelledPicker(){
        Ui.prefs().edit().putBoolean("languageSetupComplete",true).putBoolean("localBackup",false).apply();
        org.robolectric.android.controller.ActivityController<Reader> task=
            Robolectric.buildActivity(Reader.class,launch()).setup();
        Reader activity=task.get();
        assertTrue(activity.shelf.isShowing());
        activity.shelf.dismiss();
        task.pause().stop().restart().start().resume();
        assertTrue(activity.shelf.isShowing());
        activity.shelf.dismiss();
        task.pause().stop().restart().start();
        activity.onActivityResult(7,Reader.RESULT_CANCELED,null);
        task.resume();
        assertFalse(activity.shelf.isShowing());
    }
    @Test public void optionalPdfOcrIsRemembered(){
        Ui.prefs().edit().remove(PdfOcr.KEY).remove(PdfOcr.DETAILED_KEY).apply();
        reader.n=service;
        reader.add();
        Dialog add=ShadowDialog.getLatestDialog();
        // ListView creates the header and visible import rows during layout.
        View decor=add.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1300,View.MeasureSpec.EXACTLY));
        decor.layout(0,0,800,1300);
        Switch toggle=(Switch)find(decor,"Read text in PDF images");
        assertNotNull(toggle);
        assertTrue(toggle.isChecked());
        toggle.performClick();
        assertFalse(Ui.prefs().getBoolean(PdfOcr.KEY,true));
        add.dismiss();
        assertFalse(((Switch)find(reader.pdfOptions(),"Read text in PDF images")).isChecked());
    }
    @Test public void detailedPdfImportWarnsAndPreservesRegularPreferences(){
        Ui.prefs().edit().putBoolean(PdfOcr.KEY,true).putBoolean(PdfColumns.KEY,false).apply();
        View options=reader.pdfOptions();
        Switch detailed=(Switch)find(options,"Detailed PDF scan");
        Switch images=(Switch)find(options,"Read text in PDF images");
        Switch columns=(Switch)find(options,"Restore two-column PDF scans");
        assertNotNull(find(options,"This first import may take much longer, especially for large PDFs. Folio reads image text, restores two-column order, and checks small headings offline."));
        assertFalse(detailed.isChecked());
        assertTrue(images.isEnabled());
        detailed.performClick();
        assertFalse(images.isEnabled());
        assertFalse(columns.isEnabled());
        assertTrue(images.isChecked());
        assertTrue(columns.isChecked());
        assertFalse(Ui.prefs().getBoolean(PdfColumns.KEY,false));
        assertTrue(Ui.prefs().getBoolean(PdfOcr.DETAILED_KEY,false));
        Documents.PdfImportOptions detailedOptions=new Documents.PdfImportOptions(Ui.prefs());
        assertTrue(detailedOptions.images);
        assertTrue(detailedOptions.columns);
        View reopened=reader.pdfOptions();
        Switch restored=(Switch)find(reopened,"Detailed PDF scan");
        assertTrue(restored.isChecked());
        restored.performClick();
        assertTrue(((Switch)find(reopened,"Read text in PDF images")).isChecked());
        assertFalse(((Switch)find(reopened,"Restore two-column PDF scans")).isChecked());
        assertFalse(Ui.prefs().getBoolean(PdfOcr.DETAILED_KEY,false));
    }

    @Test public void readerAndSettings(){
        View root=reader.getWindow().getDecorView();
        for(String label:new String[]{"Library","Audio","Tools","+ Add"})assertNotNull(label,find(root,label));
        assertNull(find(root,"Character voices · Demo"));
        assertFalse(reader.showingHome);
        assertNull(reader.setupScreen);
        reader.n=service;
        reader.allTools();
        Dialog tools=ShadowDialog.getLatestDialog();
        View settings=find(tools.getWindow().getDecorView(),"Settings");
        while(!settings.isClickable())settings=(View)settings.getParent();
        settings.performClick();
        Dialog dialog=ShadowDialog.getLatestDialog();
        View test=find(dialog.getWindow().getDecorView(),"Test character voices");
        while(!test.isClickable())test=(View)test.getParent();
        test.performClick();
        assertTrue(reader.castLab.isShowing());
        reader.castLab.choose("es");
        assertFalse(reader.castLab.plan(reader.castLab.model).isEmpty());
        reader.castLab.dismiss();
        assertFalse(service.detecting());
        assertEquals(0,service.pos);
    }
    @Test public void perBook(){
        assertFalse(service.detecting());
        service.detect(true);
        assertTrue(service.detecting());
        String edition=service.edition().dir.getName();
        service.id="second.txt";
        assertFalse(service.detecting());
        service.id=Narrator.SAMPLE;
        service.lines=new ArrayList<>(service.lines);
        assertEquals(edition,service.edition().dir.getName());
        service.detect(false);
        assertFalse(service.detecting());
        assertNotEquals(edition,service.edition().dir.getName());
    }
}
