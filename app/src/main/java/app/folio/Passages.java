package app.folio;

import java.text.BreakIterator;
import java.util.*;

final class Passages {
    static ArrayList<String> split(String text) {
        ArrayList<String> list = new ArrayList<>();
        BreakIterator sentences = BreakIterator.getSentenceInstance();
        for (String block : text.replace("\r","").split("\n\\s*\n")) {
            String p = block.replaceAll("\\s+", " ").trim();
            sentences.setText(p);
            int a=0;
            for(int b=sentences.next(); b!=BreakIterator.DONE; a=b,b=sentences.next()) {
                int start=a;
                while(start<b) {
                    int end=Math.min(start+360,b);
                    if(end<b) {
                        int space=p.lastIndexOf(' ',end);
                        if(space>start+160) end=space;
                        if(Character.isHighSurrogate(p.charAt(end-1))) end--;
                    }
                    String s=p.substring(start,end).trim();
                    if(!s.isEmpty()) list.add(s);
                    start=end;
                }
            }
        }
        return list;
    }
}
