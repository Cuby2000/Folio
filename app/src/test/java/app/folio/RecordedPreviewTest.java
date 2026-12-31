package app.folio;

import android.content.Context;
import android.os.Looper;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowMediaPlayer;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class RecordedPreviewTest {
    @Test public void recordedSamplesAreOnlyUsedWhenStylesAreOff(){
        String path=RecordedPreview.forVoice(ModelVoices.encode(ModelVoices.QWEN,210),"en");
        assertTrue(RecordedPreview.useRecording(0,path));
        for(int smooth=0;smooth<4;smooth++)for(int expression=0;expression<3;expression++){
            int style=VoiceStyle.pack(smooth,expression);
            assertEquals(style==0,RecordedPreview.useRecording(style,path));
        }
        assertFalse(RecordedPreview.useRecording(0,null));
        assertFalse(RecordedPreview.useRecording(VoiceStyle.pack(3,2),null));
    }
    @Test public void pathsAreEngineAndLanguageSpecific(){
        Set<String> paths=new HashSet<>();
        for(String language:Director.LANGUAGES){
            for(int ref:ModelVoices.options(ModelVoices.QWEN,language)){
                String path=RecordedPreview.forVoice(ref,language);
                assertEquals("previews/qwen/"+language+"-"+ModelVoices.raw(ref)+".mp3",path);
                assertTrue(paths.add(path));
            }
        }
        assertEquals(90,paths.size());
        for(int id=200;id<220;id++){
            String lang=PremiumVoice.lang(id);
            assertEquals(RecordedPreview.standard(id),RecordedPreview.forVoice(ModelVoices.encode(ModelVoices.SUPER,id),lang));
            assertTrue(paths.add(RecordedPreview.standard(id)));
        }
        for(int id:NaturalVoices.IDS)assertTrue(paths.add(RecordedPreview.standard(id)));
        assertEquals("previews/230.mp3",RecordedPreview.standard(230));
        assertNull(RecordedPreview.standard(-1));
        assertNull(RecordedPreview.standard(10000));
        assertNull(RecordedPreview.forVoice(ModelVoices.encode(ModelVoices.QWEN,210),"ro"));
    }

    @Test public void switchingAndStoppingWhilePreparing(){
        Context app=RuntimeEnvironment.getApplication();
        ShadowMediaPlayer.setMediaInfoProvider(source->new ShadowMediaPlayer.MediaInfo(1500,50));
        RecordedPreview preview=new RecordedPreview();
        List<String> events=new ArrayList<>();
        Runnable error=()->fail("Player error");
        assertFalse(preview.play(app,"previews/missing.mp3",()->fail(),()->fail(),error));
        assertTrue(preview.play(app,"previews/200.mp3",()->fail(),()->fail(),error));
        assertTrue(preview.play(app,"previews/qwen/en-210.mp3",()->events.add("playing"),()->events.add("done"),error));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(100,TimeUnit.MILLISECONDS);
        assertEquals(Collections.singletonList("playing"),events);
        preview.stop();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2,TimeUnit.SECONDS);
        assertEquals(Collections.singletonList("playing"),events);
        assertTrue(preview.play(app,"previews/230.mp3",()->events.add("lola"),()->events.add("done"),error));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2,TimeUnit.SECONDS);
        assertEquals(Arrays.asList("playing","lola","done"),events);
    }
}
