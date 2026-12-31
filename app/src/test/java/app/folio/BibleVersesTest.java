package app.folio;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class BibleVersesTest {
    @Test public void scriptureMetadataInDisplayOnly(){
        String raw="Biblia\n\nFacerea\n\nCAP I\n\n1 La început erau 40 de stele.\n2 Următoarea frază.\n3 Altă frază.\n\nIeșirea\n\nCAP I\n\n1:1 Alt text.\n1:2 Al doilea verset.";
        List<String> source=Passages.split(raw);
        BibleVerses verse=BibleVerses.analyze(raw,source,Chapters.scan(raw,source));
        assertTrue(verse.active());
        List<String> speech=verse.speech(source);
        assertEquals(source.size(),speech.size());
        assertEquals("",speech.get(0));
        assertEquals("",speech.get(1));
        assertEquals("",speech.get(2));
        assertEquals(-1,verse.labels(2).get(0).number);
        assertEquals(1,verse.labels(3).get(0).number);
        assertTrue(verse.starts(3));
        assertEquals("1 La început erau 40 de stele.\n2 Următoarea frază.\n3 Altă frază.",verse.display(3,source.get(3)));
        assertEquals("La început erau 40 de stele. Următoarea frază. Altă frază.",speech.get(3));
        assertEquals("Alt text. Al doilea verset.",speech.get(speech.size()-1));
    }

    @Test public void contiguousInlineVerseMarkersCreateLineBreaks(){
        String raw="Biblia\n\nFacerea\n\nCAP I\n\nIar 23 făcu cerul 24 și pământul 25 și toate celelalte.";
        List<String> source=Passages.split(raw);
        BibleVerses verses=BibleVerses.analyze(raw,source,Chapters.scan(raw,source));
        assertEquals("Iar făcu cerul și pământul și toate celelalte.",verses.speech(source).get(3));
        assertEquals("Iar\n23 făcu cerul\n24 și pământul\n25 și toate celelalte.",verses.display(3,source.get(3)));
    }

    @Test public void ordinaryBooksKeepNumbersAndSilenceHeadings(){
        String raw="Chapter 1\n\n1 A title.\n2 Be careful.\n\nChapter 2\n\nThere were 40 people.";
        List<String> source=Passages.split(raw);
        BibleVerses verses=BibleVerses.analyze(raw,source,Chapters.scan(raw,source));
        assertEquals("",verses.speech(source).get(0));
        assertEquals(source.size(),verses.speech(source).size());
        assertTrue(verses.speech(source).stream().anyMatch(s->s.contains("40 people")));
        assertEquals(source.get(0),verses.display(0,source.get(0)));
    }

    @Test public void ordinaryHeadingKeepsFollowingProse(){
        List<String> source=java.util.Arrays.asList("Chapter 1 The beginning. The story starts here.","Later text.");
        List<Chapters.Entry> chapters=java.util.Collections.singletonList(new Chapters.Entry(0,"Chapter 1 The beginning."));
        BibleVerses view=BibleVerses.analyze("",source,chapters);
        assertEquals("The story starts here.",view.speech(source).get(0));
        assertEquals(source.get(0),view.display(0,source.get(0)));
        assertEquals("Later text.",view.speech(source).get(1));
    }

    @Test public void silentAndSpokenBibleSegmentsUseOneRate(){
        Recording.Clip silence=Recording.bibleSilence();
        Recording.Clip voice=Recording.bibleRate(new Recording.Clip(new short[]{100,200},48000));
        assertEquals(silence.rate,voice.rate);
        assertEquals(1,voice.pcm.length);
        assertEquals(100,voice.pcm[0]);
        for(short sample:silence.pcm)assertEquals(0,sample);
    }
}
