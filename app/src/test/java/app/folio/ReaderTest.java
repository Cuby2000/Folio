package app.folio;

import android.app.Dialog;
import android.content.Context;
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
