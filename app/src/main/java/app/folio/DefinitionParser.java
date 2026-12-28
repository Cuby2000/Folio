package app.folio;

import java.util.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/** Return actual definition senses, never a table of contents or a full scraped article. */
final class DefinitionParser {
    static final String POS="noun|proper noun|verb|adjective|adverb|pronoun|preposition|conjunction|interjection|determiner|article|numeral|particle|prefix|suffix|phrase|idiom|abbreviation|initialism|acronym|letter|symbol|participle|postposition|sustantivo(?: .*)?|nombre(?: .*)?|verbo(?: .*)?|adjetivo(?: .*)?|adverbio|pronombre|preposición|conjunción|interjección|locución(?: .*)?|artículo|numeral|sigla|abreviatura|substantiv(?: .*)?|verb(?: .*)?|adjectiv(?: .*)?|adverb(?: .*)?|pronume|prepoziție|conjuncție|interjecție|nom(?: .*)?|verbe(?: .*)?|adjectif(?: .*)?|adverbe|pronom|préposition|conjonction|interjection|locution(?: .*)?|déterminant|substantiv(?:um)?|adjektiv|adverb|pronomen|präposition|konjunktion|interjektion|artikel|zahlwort|eigenname|sostantivo|aggettivo|avverbio|verbo|substantivo|adjetivo";
    static String parse(String html,String lang,boolean selectedSection){
        Element doc=Jsoup.parse(html).body();
        doc.select("#toc,.toc,.mw-editsection,script,style,table,.navbox,.NavFrame,.translations,.references,sup,figure,.mw-collapsible").remove();
        String nativeName=Locale.forLanguageTag(lang).getDisplayLanguage(Locale.forLanguageTag(lang)).toLowerCase(Locale.ROOT);
        boolean active=selectedSection,inPos=false;
        int posDepth=0,count=0;
        String heading="";
        LinkedHashSet<String> seen=new LinkedHashSet<>();
        StringBuilder result=new StringBuilder();
        for(Element el:doc.select("h2,h3,h4,h5,h6,ol,dl")){
            if(el.tagName().matches("h[2-6]")){
                int depth=Integer.parseInt(el.tagName().substring(1));
                String label=el.text().trim().replaceFirst("\\s+[0-9]+$","");
                String lower=label.toLowerCase(Locale.ROOT);
                if(depth==2){
                    active=lower.equals(nativeName)||("es".equals(lang)&&lower.equals("castellano"));
                    inPos=false;
                }
                if(active&&lower.matches(POS)){
                    heading=label;inPos=true;posDepth=depth;count=0;
                }else if(depth<=posDepth||lower.matches(".*(translation|traducci|synonym|sinónim|antonym|antónim|example|ejemplo|pronunciation|etymolog|etimolog|conjugat|declension|usage note).*")){
                    inPos=false;
                }
                continue;
            }
            if(!active||!inPos||el.parents().stream().anyMatch(p->p.tagName().equals("li")||p.tagName().equals("dd")))continue;
            // Wiktionary uses ordered lists in most editions and definition lists in Spanish.
            for(Element item:el.children()){
                if(!(item.tagName().equals("li")||item.tagName().equals("dd")))continue;
                Element copy=item.clone();copy.select("ul,ol,dl,.quotation,.example,.usage-example,.reference").remove();
                String sense=copy.text().trim();
                if(sense.length()<2||sense.length()>1400||!seen.add(sense)||seen.size()>20)continue;
                if(count==0){if(result.length()>0)result.append("\n\n");result.append(heading).append("\n");}
                result.append(++count).append(". ").append(sense).append("\n");
            }
        }
        String text=result.toString().trim();
        return text.isEmpty()?null:text;
    }
}
