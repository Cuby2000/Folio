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
        service=Robolectric.buildService(Narrator.class).get();
        service.prefs=app.getSharedPreferences("state",Context.MODE_PRIVATE);
        service.books=app.getSharedPreferences("books",Context.MODE_PRIVATE);
        service.id="first.txt";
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
    @Test public void repeatableBookPlan()throws Exception{
        service.setCast(true);
        service.worker.submit(()->{}).get();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(service.castEnabled());
        assertEquals(4,service.castPlan().stream().flatMap(List::stream).map(p->p.voice).distinct().count());
        String edition=service.edition().dir.getName();
        service.selectNarration(false);
        service.worker.submit(()->{}).get();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(edition,service.edition().dir.getName());
        service.setCast(false);
        assertNotEquals(edition,service.edition().dir.getName());
    }
    @Test @Config(qualifiers="w320dp-h568dp-port")
    public void largeTextAndChapters(){
        RuntimeEnvironment.setFontScale(1.6f);
        service.chapters=Collections.singletonList(new Chapters.Entry(0,"Chapter One"));
        reader.render();
        assertNotNull(find(reader.body,"Chapters"));
        assertNotNull(reader.voice.getContentDescription());
        assertNotNull(reader.play.getContentDescription());
        assertFalse(reader.previous.isEnabled());
        RuntimeEnvironment.setFontScale(1f);
    }
    @Test public void navigation(){
        assertNull(ShadowDialog.getLatestDialog());
        assertFalse(service.detection());
        for(String label:new String[]{"Library","Audio","Tools","+ Add"}){
            TextView button=find(reader.navigation,label);
            assertNotNull(label,button);assertTrue(button.isEnabled());
            assertTrue(button.getMinHeight()>=reader.dp(48));
        }
        assertNull(find(reader.body,"Chapters"));
        assertNotNull(find(reader.body,"Notes"));
        find(reader.navigation,"Tools").performClick();
        Dialog tools=ShadowDialog.getLatestDialog();
        View panel=tools.getWindow().getDecorView();
        for(int label:new int[]{R.string.ui_reading_tools,R.string.appearance,R.string.ui_playback,
                R.string.voices,R.string.settings,R.string.test_cast,R.string.ui_translate_listen})
            assertNotNull(Ui.s(label),find(panel,Ui.s(label)));
        assertNull(find(panel,"Chapters"));
        Switch toggle=(Switch)find(panel,Ui.s(R.string.detect));
        assertFalse(toggle.isChecked());
        toggle.performClick();
        assertTrue(service.detection());
        service.id="second.txt";assertFalse(service.detection());
        service.id="first.txt";assertTrue(service.detection());
    }
    @Test @Config(qualifiers="w320dp-h568dp-port")
    public void labIsIsolated(){
        service.pos=2;
        Map<String,?> before=service.prefs.getAll();
        reader.testCast("en");
        View lab=reader.castLab.getWindow().getDecorView();
        assertNotNull(find(lab,Cast.EN_TEXT));
        find(lab,"Español").performClick();
        EditText text=(EditText)find(lab,Cast.ES_TEXT);
        text.setText("Mara dijo: «Hola.»");
        assertNotNull(find(lab,"Mara · "+Neural.name(211)));
        reader.castLab.onBackPressed();
        assertFalse(service.choosing);
        assertEquals(2,service.pos);
        assertEquals(before,service.prefs.getAll());
        assertTrue(service.books.getAll().isEmpty());
    }
    @Test @Config(qualifiers="w568dp-h320dp-land")
    public void preservesChoices(){
        service.prefs.edit().putInt("speaker.first.txt",207).putBoolean("voice.manual.first.txt",true)
            .putBoolean("cast.on.first.txt",true).putInt("first.txt",5).apply();
        assertEquals(207,service.selectedVoice());
        service.setCast(false);
        assertEquals(207,service.speaker);assertFalse(service.detection());
        assertEquals(5,service.prefs.getInt("first.txt",0));
        assertTrue(service.prefs.getBoolean("voice.manual.first.txt",false));
        reader.add();
        FolioSheet menu=(FolioSheet)ShadowDialog.getLatestDialog();
        assertEquals(5,menu.spec.items.length);menu.onBackPressed();assertFalse(menu.isShowing());
    }
}
