package app.folio;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class BookReadCacheTest {
    @Test public void corruptAndStaleCachesRebuildWithoutChangingPositions() throws Exception {
        Context context=RuntimeEnvironment.getApplication();
        String id="reader-cache-fixture";
        context.getSharedPreferences("state",0).edit().putString("lang."+id,"en").apply();
        try{
            try(OutputStream out=context.openFileOutput(id,0)){
                out.write("Chapter 1\n\nOne sentence. Another sentence.\n\nChapter 2\n\nFinal words.".getBytes(StandardCharsets.UTF_8));
            }
            BookReadCache.Book first=BookReadCache.load(context,id);
            File cache=new File(context.getCacheDir(),"reader-"+id+".index");
            assertTrue(cache.isFile());
            long timestamp=cache.lastModified();
            BookReadCache.Book reopen=BookReadCache.load(context,id);
            assertEquals(timestamp,cache.lastModified());
            assertEquals(first.signature,reopen.signature);
            assertEquals(first.chapters.get(1).position,reopen.chapters.get(1).position);
            try(FileOutputStream out=new FileOutputStream(cache)){out.write(17);}
            BookReadCache.Book recovered=BookReadCache.load(context,id);
            assertEquals(first.lines,recovered.lines);
            assertEquals(first.signature,recovered.signature);
            try(OutputStream out=context.openFileOutput(id,Context.MODE_APPEND)){
                out.write("\n\nOne more sentence.".getBytes(StandardCharsets.UTF_8));
            }
            assertNotEquals(first.signature,BookReadCache.load(context,id).signature);
        }finally{
            BookReadCache.clear(context,id);
            context.deleteFile(id);
            context.getSharedPreferences("state",0).edit().remove("lang."+id).apply();
        }
    }
}
