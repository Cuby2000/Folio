package app.folio;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Index over existing sentence positions; never changes bookmarks or recordings. */
final class Chapters {
    static final class Entry {
        final int position; final String title;
        final int level;
        final boolean bible; final String book;
        final int character,pdfPage;
        final float pdfTop;
        Entry(int position,String title){this(position,title,3);}
        Entry(int position,String title,int level){this(position,title,level,false);}
        Entry(int position,String title,int level,boolean bible){
            this(position,title,level,bible,0);
        }
        Entry(int position,String title,int level,boolean bible,int character){
            this(position,title,level,bible,character,-1,0);
        }
        Entry(int position,String title,int level,boolean bible,int character,int pdfPage,float pdfTop){
            this.position=position;this.title=title;this.level=level;this.bible=bible;this.character=character;
            this.pdfPage=pdfPage;this.pdfTop=pdfTop;this.book=null;
        }
        Entry(int position,String title,int level,String book){
            this.position=position;this.title=title;this.level=level;this.book=book;
            this.bible=false;this.character=0;this.pdfPage=-1;this.pdfTop=0;
        }
    }
    private static final Pattern EXPLICIT=Pattern.compile("(?iu)^(?:chapter|cap[ií]tulo|chapitre|capitol(?:ul)?|kapitel|part(?:e|ie)?|book|libro)\\s+(?:\\d{1,3}|[ivxlcdm]{1,10}|one|two|three|four|five|six|seven|eight|nine|ten|uno|dos|tres|cuatro|cinco)\\b.*");
    private static final Pattern NUMBER=Pattern.compile("^\\s*(\\d{1,3})[.)]?\\s+(\\p{Lu}[^\\n]{3,150})$");
    private static final Pattern FRONT=Pattern.compile("(?iu)^(?:introduction|introducci[oó]n|prologue|pr[oó]logo|preface|prefacio|epilogue|ep[ií]logo|conclusion|conclusi[oó]n|afterword|acknowledgments|agradecimientos)(?:\\s*[:—–-]\\s*.*)?$");
    private static final Pattern CONTENTS=Pattern.compile("(?iu)^(?:table of contents|contents|contenido|[ií]ndice|sommaire|cuprins)\\s*$");
    private static final Pattern BACK=Pattern.compile("(?iu)^(?:notes|notas(?: al final)?|endnotes|footnotes|references|referencias(?: bibliogr[aá]ficas)?|bibliograf[ií]a|bibliography|[ií]ndice anal[ií]tico|index|works cited)\\s*[:.]?$");
    private static final Pattern CITATION=Pattern.compile("(?iu)^(?:este p[aá]rrafo|esta l[ií]nea|esta frase|esta cita|this paragraph|this line|this quote|see(?: also)?|cf|ibid|op[.] cit|ibíd|cited in|quoted in|footnote|nota al pie|citado en|v[eé]ase|consultado|retrieved|adaptado|adapted)\\b.*");
    private static final Pattern SOURCE=Pattern.compile("(?iu).*(?:\\b(?:pp?|vol|ed|fig)\\.\\s*\\d|\\bet al\\b|\\b(?:doi|isbn)\\b|https?://|\\.{3,}\\s*\\d+\\s*$|\\b\\p{L}+,\\s*\\p{L}\\.).*");
    private static String tidy(String s){return s.replaceAll("\\s+"," ").trim();}
    static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static boolean heading(String s){
        if(s.length()<2||s.length()>170||SOURCE.matcher(s).matches())return false;
        if(EXPLICIT.matcher(s).matches()||FRONT.matcher(s).matches())return true;
        Matcher number=NUMBER.matcher(s);
        if(!number.matches())return false;
        String title=number.group(2);
        return title.split("\\s+").length<=16&&!title.matches(".*[.!?]$")&&!CITATION.matcher(title).matches()
            &&!title.matches("(?iu).*(?:https?://|www\\.|\\b(?:doi|isbn)\\b|\\b(?:18|19|20)\\d{2}\\b|[«»“”]).*");
    }
    private static int number(String s){
        Matcher m=Pattern.compile("(?iu)^(?:(?:chapter|cap[ií]tulo|chapitre|capitol(?:ul)?|kapitel)\\s+)?(\\d{1,3})(?:\\b|[.)])").matcher(s);
        return m.find()?Integer.parseInt(m.group(1)):-1;
    }
    private static boolean compatible(String a,String b){
        String x=norm(a),y=norm(b);
        return x.equals(y)||x.startsWith(y+" ")||y.startsWith(x+" ")||
            (x.matches("(?iu)(chapter|capitulo|chapitre|capitol|kapitel) \\d+")&&number(a)==number(b));
    }
    private static String key(String s){
        String n=norm(s);
        Matcher m=Pattern.compile("^(chapter|capitulo|chapitre|capitolul|capitol|kapitel) ([0-9]+|[ivxlcdm]+)\\b").matcher(n);
        if(m.find())return "chapter "+m.group(2);
        m=NUMBER.matcher(s);
        if(m.matches())return "chapter "+m.group(1);
        return n;
    }
    // Levels leave room between parts, books and numbered sections. Keep the
    // original passage offsets even when a heading spans several sentences.
    private static final Pattern DIVISION=Pattern.compile("(?iu)^(?:volume|volumen|volumul|tome|part|parte|partea|partie|unit|unidad|unitatea|unité|book|libro|livre|cartea|section|sección|secțiunea|subsection|subsección|subsecțiunea|lesson|lección|leçon|lecția|module|módulo|modulul|appendix|apéndice|annexe|anexa)\\s+(?:[0-9]+(?:[.]\\d+)*|[ivxlcdm]+|[a-z]|one|two|three|four|five|six|seven|eight|nine|ten|uno|dos|tres|cuatro|cinco)\\b.*");
    private static final Pattern DECIMAL=Pattern.compile("^(\\d{1,3}(?:[.]\\d{1,3}){1,5})[.):]?\\s+([\\p{L}].*)");
    private static final Pattern LABEL=Pattern.compile("^(#{1,6})\\s+(.+)");
    private static final Pattern VERSE=Pattern.compile("(?iu)^(?:((?:[1-3] )?\\p{Lu}[\\p{L} '-]{1,25}) )?(\\d{1,3}):\\d{1,3}\\s+.+");
    private static final Pattern SCRIPTURE=Pattern.compile("(?iu)^((?:[123] )?(?:Genesis|Génesis|Genèse|Geneza|Exodus|Éxodo|Exode|Exodul|Leviticus|Levítico|Numbers|Números|Deuteronomy|Deuteronomio|Joshua|Josué|Judges|Jueces|Ruth|Rut|Samuel|Kings|Reyes|Chronicles|Crónicas|Ezra|Esdras|Nehemiah|Nehemías|Esther|Ester|Job|Psalms?|Salmos?|Psaumes?|Psalmii|Proverbs|Proverbios|Ecclesiastes|Eclesiastés|Song of Solomon|Cantares|Isaiah|Isaías|Jeremiah|Jeremías|Lamentations|Lamentaciones|Ezekiel|Ezequiel|Daniel|Hosea|Oseas|Joel|Amos|Amós|Obadiah|Abdías|Jonah|Jonás|Micah|Miqueas|Nahum|Habakkuk|Habacuc|Zephaniah|Sofonías|Haggai|Hageo|Zechariah|Zacarías|Malachi|Malaquías|Matthew|Mateo|Matthieu|Matei|Mark|Marcos|Marc|Marcu|Luke|Lucas|Luc|Luca|John|Juan|Jean|Ioan|Acts|Hechos|Romans|Romanos|Corinthians|Corintios|Galatians|Gálatas|Ephesians|Efesios|Philippians|Filipenses|Colossians|Colosenses|Thessalonians|Tesalonicenses|Timothy|Timoteo|Titus|Tito|Philemon|Filemón|Hebrews|Hebreos|James|Santiago|Peter|Pedro|Jude|Judas|Revelation|Apocalipsis))(?:(?: +)(\\d{1,3}))?$");
    private static final Pattern TESTAMENT=Pattern.compile("(?iu)^(?:the )?(?:old|new|antiguo|nuevo|ancien|nouveau|vechiul|noul) testament[o]?$");
    private static final Pattern LEADERS=Pattern.compile(".*(?:[.…·]{2,}|…)\\s*\\d+\\s*$");
    private static final Pattern SPACE=Pattern.compile("\\s+");
    private static final Pattern ROMAN=Pattern.compile("^(?=[IVXL])L?(?:XL|X{0,3})(?:IX|IV|V?I{0,3})[.]?$");
    private static final Pattern BOOK_TITLE=Pattern.compile("(?iu)^(?:the )?(?:(?:first|second|third|fourth|fifth) )?(?:book of (?:moses[, ]+called )?|gospel (?:according to|of) (?:saint |st[.] )?|libro de |evangelio según (?:san )?)(.+)$");
    private static int letters(String s){
        int count=0;
        for(int i=0;i<s.length();i++)if(s.charAt(i)>' ')count++;
        return count;
    }
    private static int level(String s){
        String n=norm(s);
        if(TESTAMENT.matcher(s).matches()||n.matches("(volume|volumen|volumul|tome) .*"))return 0;
        if(n.matches("(part|parte|partea|partie|unit|unidad|unitatea|unite|module|modulo|modulul) .*"))return 1;
        if(n.matches("(book|libro|livre|cartea) .*"))return 2;
        if(n.startsWith("subsec"))return 5;
        if(n.startsWith("sec")||n.startsWith("le")){
            int dots=0;
            for(int i=1;i+1<s.length();i++)if(s.charAt(i)=='.'&&Character.isDigit(s.charAt(i-1))&&Character.isDigit(s.charAt(i+1)))dots++;
            return 4+Math.max(0,dots-1);
        }
        return 3;
    }
    private static final class Bible {
        private static final Map<String,String> NAMES=new HashMap<>();
        private static final Map<String,String> ROMANIAN=new HashMap<>();
        static {
            for(String pair:("Genesis=Facerea;Exodus=Ieșirea;Leviticus=Leviticul;Numbers=Numerile;Deuteronomy=Deuteronomul;"+
                "Joshua=Iosua;Judges=Judecătorii;Ruth=Rut;Kings=Împărățiilor;Chronicles=Paralipomena;"+
                "Ezra=Esdra;Nehemiah=Neemia;Esther=Estera;Job=Iov;Psalms=Psalmii;James=Iacov;"+
                "Sirach=Înțelepciunea lui Isus a lui Sirah;Matthew=Matei;Mark=Marcu;Luke=Luca;John=Ioan;Acts=Faptele Apostolilor;Romans=Romani;Revelation=Apocalipsa").split(";")){
                String[] parts=pair.split("=");
                ROMANIAN.put(parts[0],parts[1]);
            }
        }
        static {
            for(String group:(
                "Genesis|Geneza|Facerea|Geneză|Génesis|Genèse;Exodus|Exodul|Ieșirea|Éxodo|Exode;Leviticus|Leviticul|Levitic|Levítico|Lévitique;Numbers|Numerii|Numerile|Números|Nombres;Deuteronomy|Deuteronomul|A doua lege|Deuteronomio|Deutéronome;"+
                "Joshua|Iosua|Isus Navi|Iisus Navi|Iosue|Josué;Judges|Judecători|Judecătorii|Jueces|Juges;Ruth|Rut;Samuel;Kings|Regi|Regii|Împărați|Împărații|Împărății|Împărățiilor|Reyes|Rois;Chronicles|Cronici|Cronicile|Paralipomena|Paralipomenon|Crónicas|Chroniques;"+
                "Ezra|Ezdra|Esdra|Esdras;Nehemiah|Neemia|Nehemías|Néhémie;Esther|Estera|Ester;Tobit|Tovit|Tobia|Tobias;Judith|Iudita|Judit;Maccabees|Macabei|Macabeilor|Macabeos;Job|Iov;Psalms|Psalmi|Psalmii|Psaltirea|Salmos|Psaumes;"+
                "Proverbs|Proverbe|Proverbele|Pilde|Pildele|Proverbios|Proverbes;Ecclesiastes|Eclesiastul|Ecclesiastul|Eclesiastés|Ecclésiaste;Song of Solomon|Cântarea Cântărilor|Cantares|Cantique des cantiques;Wisdom|Înțelepciunea lui Solomon;Sirach|Sirah|Isus Sirah|Înțelepciunea Isus Sirah|Ecclesiasticul;"+
                "Isaiah|Isaia|Isaías|Ésaïe;Jeremiah|Ieremia|Jeremías|Jérémie;Lamentations|Plângerile|Plângerile lui Ieremia|Lamentaciones;Baruch|Baruh;Ezekiel|Iezechiel|Ezechiel|Ezequiel;Daniel;Hosea|Osea|Oseas|Osée;Joel|Ioil;Amos;Obadiah|Avdie|Abdias;Jonah|Iona|Jonás|Jonas;Micah|Miheia|Mica|Miqueas;Nahum|Naum;Habakkuk|Avacum|Habacuc;Zephaniah|Sofonie|Sofonías|Sophonie;Haggai|Agheu|Hageo|Aggée;Zechariah|Zaharia|Zacarías|Zacharie;Malachi|Maleahi|Malaquías|Malachie;"+
                "Matthew|Matei|Mateiu|Mateo|Matthieu;Mark|Marcu|Marcos|Marc;Luke|Luca|Lucas|Luc;John|Ioan|Ioann|Juan|Jean;Acts|Faptele Apostolilor|Faptele Sfinților Apostoli|Hechos|Hechos de los Apóstoles|Actes;Romans|Romani|Romanos|Romains;Corinthians|Corinteni|Corintheni|Corintieni|Corintios|Corinthiens;Galatians|Galateni|Gálatas|Galates;Ephesians|Efeseni|Efesios|Éphésiens;Philippians|Filipeni|Filipenses|Philippiens;Colossians|Coloseni|Colosenses|Colossiens;Thessalonians|Tesaloniceni|Thessaloniceni|Tesalonicenses|Thessaloniciens;Timothy|Timotei|Timoteo|Timothée;Titus|Tit|Tito|Tite;Philemon|Filimon|Filemon|Philémon;Hebrews|Evrei|Ebrei|Hebreos|Hébreux;James|Iacov|Santiago|Jacques;Peter|Petru|Pedro|Pierre;Jude|Iuda|Judas;Revelation|Apocalipsa|Apocalipsis|Apocalypse"
                ).split(";")){
                String[] names=group.split("\\|");
                for(String name:names)NAMES.put(norm(name),names[0]);
            }
        }
        private static final Pattern CHAPTER=Pattern.compile("^(?:cap(?:itol(?:ul|o)?|itulo|it)?|chapter|chapitre|psalm(?:ul)?|salmo)\\s+(\\d{1,3}|[ivxlcdm]{1,9})(?:\\b|$)");
        private static final Pattern SPLIT_ROMAN=Pattern.compile("(?i:\\bcap(?:itolul)?[.]?[ \\t]+)([IVXLCDM]+(?:[ \\t]+[IVXLCDM]+)+)\\b");
        private static final Pattern CANONICAL_ROMAN=Pattern.compile("(?=[IVXLCDM])C?(?:XC|XL|L?X{0,3})(?:IX|IV|V?I{0,3})");
        private static final Pattern INLINE_CAP=Pattern.compile("^(.{2,65}?) (?:cap|capitolul) (\\d{1,3}|[ivxlcdm]{1,9})(?: |$)");
        private static final Pattern CAP_TOKEN=Pattern.compile("(?iu)\\bcap(?:itolul)?\\b");
        private static final Pattern REFERENCE=Pattern.compile("^(.{2,45}?)\\s+(\\d{1,3})\\s*[:.,]\\s*\\d{1,3}\\s+\\p{L}.*");
        private static final Pattern VERSE_ONLY=Pattern.compile("^(\\d{1,3}):\\d{1,3}\\s+\\p{L}.*");
        private static final Pattern ORDINAL=Pattern.compile("\\b(?:([123])|([iv]{1,3})|(?:cea )?(dintiiu|dentiiu|dintii|dentii|intai|intaia|intii|prima|doua|treia|patra|cincea))\\b");
        private final Map<String,List<Section>> sections=new LinkedHashMap<>();
        private Section active;
        private boolean named, romanian;
        private String pendingTitle="";
        private int pendingPosition;
        private int prose,lineCharacter;
        private Entry unassignedOpening;
        private boolean ambiguousOpening;
        private final List<Entry> recentOpening=new ArrayList<>();
        private boolean recentRestart;
        private final java.util.function.IntUnaryOperator pageAt;
        private final Map<Integer,String> observedOpenings;

        Bible(java.util.function.IntUnaryOperator pageAt,Map<Integer,String> observedOpenings){
            this.pageAt=pageAt;this.observedOpenings=observedOpenings;
        }

        private static String historicalName(String line){
            if(line.startsWith("dela "))line="de la "+line.substring(5);
            switch(line){
                case "preotia": case "preotiia": return "Leviticus";
                case "a doua lege": case "legea a doua":
                case "a doao leage": case "a doua leage": case "a doao lege": return "Deuteronomy";
                case "de la mathei": case "de la matthei": case "de la matei":
                case "de la matthei sfinta evanghelie": case "de la mathei sfinta evanghelie":
                case "de la matthei svinta evanghelie": case "de la mathei svinta evanghelie":
                case "evanghelia de la matthei": case "evanghelia de la mathei": return "Matthew";
                case "de la marco": case "de la marcu": case "evanghelia de la marco": return "Mark";
                case "catra rimleani": case "catra rimleni": case "catre rimleani":
                case "cea catra rimleani carte trimisa": return "Romans";
                default: return null;
            }
        }

        private static String name(String line){
            line=line.replaceFirst("^(?:i isus|i i sus) navi$", "iisus navi");
            if(line.matches("(?:[a-z] ){3,}[a-z]"))line=line.replace(" ","");
            String historical=historicalName(line);
            if(historical!=null)return historical;
            if(line.replace(" ","").equals("facerea")||
                line.endsWith(" facerea")&&line.contains("scriptura")&&line.contains("noaua"))
                return "Genesis";
            String title=line
                .replaceAll("\\b(?:sfanta|sfintului|sfantului|sfintul|sfantul|sfintei|soborniceasca|apostolului|apostol|prorocului|proorocului|prorocul|profetului|lui|de la|catre|dupa|dupre|de|din|a|al|cea|cel|cartea|carte|evanghelia|evangheliia|evanghelie|epistola|scrisoarea|the|book|of|gospel|according to|saint|st|libro|livre|evangelio|segun|san|epitre|selon)\\b"," ")
                .replaceAll(" +"," ").trim();
            Matcher ordinal=ORDINAL.matcher(title);
            int number=0;
            if(ordinal.find()){
                String numeral=ordinal.group();
                number=numeral.equals("doua")?2:numeral.equals("treia")?3:numeral.equals("patra")?4:numeral.equals("cincea")?5:chapterNumber(numeral);
                if(number<1)number=1;
                title=(title.substring(0,ordinal.start())+" "+title.substring(ordinal.end())).trim().replaceAll(" +"," ");
            }
            if(title.equals("moisi")||title.equals("moise")||title.equals("moses")){
                return number>=1&&number<=5?new String[]{"Genesis","Exodus","Leviticus","Numbers","Deuteronomy"}[number-1]:null;
            }
            String canonical=NAMES.get(title);
            if("Joshua".equals(canonical))number=0;
            return canonical==null?null:(number==0?"":number+" ")+canonical;
        }

        private static int chapterNumber(String value){
            if(Character.isDigit(value.charAt(0)))return Integer.parseInt(value);
            String symbols="ivxlcdm";
            int[] values={1,5,10,50,100,500,1000};
            int sum=0,previous=0;
            for(int i=value.length()-1;i>=0;i--){
                int idx=symbols.indexOf(value.charAt(i));
                if(idx<0)return 0;
                int next=values[idx];
                sum+=next<previous?-next:next;
                previous=next;
            }
            return sum;
        }
        private void start(String key,String label,int position){
            if(active!=null&&active.key.equals(key))return;
            active=new Section(key,label,position,prose);
            sections.computeIfAbsent(key,k->new ArrayList<>()).add(active);
            recentOpening.clear();
        }
        private void chapter(String n,int position){
            int number=chapterNumber(n);
            if(active==null){
                if(number==1){
                    if(unassignedOpening==null)unassignedOpening=new Entry(position,"1",3,true,lineCharacter);
                    else ambiguousOpening=true;
                }
                return;
            }
            if(number==1){
                recentOpening.clear();
                recentRestart=!active.chapters.isEmpty();
            }
            if(number==1||!recentOpening.isEmpty()&&number==recentOpening.size()+1)
                recentOpening.add(new Entry(position,Integer.toString(number),3,true,lineCharacter));
            int limit=active.key.equals("Genesis")?50:active.key.equals("Exodus")?40:150;
            if(number>0&&number<=limit)
                active.chapters.putIfAbsent(number,new Entry(position,Integer.toString(number),3,true,lineCharacter));
        }

        private void runningTitle(String key,String line,int position){
            if(active!=null&&active.key.equals(key))return;
            Entry opening=recentOpening.isEmpty()?null:recentOpening.get(0);
            // A later running title can identify an unreadable opening. Keep
            // the observed CAP I and leave a previous book's own CAP I alone.
            if(opening!=null&&active!=null&&recentRestart&&opening.position>active.position&&
                pageAt!=null&&pageAt.applyAsInt(position)-pageAt.applyAsInt(opening.position)<=2&&
                position-opening.position<=250){
                List<Entry> recovered=new ArrayList<>(recentOpening);
                active.chapters.values().removeIf(chapter->chapter.position>=opening.position);
                start(key,line,opening.position);
                for(Entry chapter:recovered)active.chapters.put(Integer.parseInt(chapter.title),chapter);
                active.body=1;
            }else start(key,line,position);
        }
        private static String joinRoman(String text){
            Matcher match=SPLIT_ROMAN.matcher(text);
            if(!match.find())return text;
            String joined=match.group(1).replaceAll("\\s+","");
            if(!CANONICAL_ROMAN.matcher(joined).matches())return text;
            return text.substring(0,match.start(1))+joined+text.substring(match.end(1));
        }

        void line(String line,int position,int character){
            lineCharacter=character;
            String previousTitle=pendingTitle;
            pendingTitle="";
            if(line.length()>300){
                prose++;
                if(active!=null)active.body=prose-active.begin;
                return;
            }
            String normalized=norm(joinRoman(line));
            if(!romanian&&normalized.matches(".*\\b(?:facerea|iesirea|numerile|moisi|dentiiu|imparatiilor|judecatorii|dumnezeu)\\b.*"))
                romanian=true;
            if(historicalName(normalized)!=null)romanian=true;
            if(normalized.matches("^(?:sfanta |sfintele |the holy |la sainte )?(?:biblia|bible|biblie|scriptura)(?: .*|$)")
                ||TESTAMENT.matcher(line).matches())named=true;
            if(LEADERS.matcher(line).matches())return;
            Matcher reference=REFERENCE.matcher(line);
            if(reference.matches()){
                String label=reference.group(1);
                String key=name(norm(label));
                if(key!=null){
                    if(active==null||!active.key.equals(key))start(key,label,position);
                    chapter(reference.group(2),position);
                    prose++;
                    active.body=prose-active.begin;
                    return;
                }
            }
            Matcher verse=VERSE_ONLY.matcher(line);
            if(verse.matches()&&active!=null){
                chapter(verse.group(1),position);
                prose++;
                active.body=prose-active.begin;
                return;
            }
            Matcher inline=INLINE_CAP.matcher(normalized);
            if(inline.find()){
                String prefix=inline.group(1).replaceFirst("^\\d+ ", "");
                String key=name(prefix);
                if(key==null)key=NAMES.get(prefix.replace(" ",""));
                if(key!=null){
                    if(historicalName(prefix)!=null)romanian=true;
                    start(key,prefix,position);
                    Matcher cap=CAP_TOKEN.matcher(line);
                    if(cap.find())lineCharacter+=cap.start();
                    chapter(inline.group(2),position);
                    prose++;
                    active.body=prose-active.begin;
                    return;
                }
            }
            int isolated=scanChapterNumber(line);
            if(isolated>0){
                if(isolated==1&&!observedOpenings.isEmpty()){
                    String key=observedOpenings.get(pageAt.applyAsInt(position));
                    if(key!=null){romanian=true;start(key,ROMANIAN.get(key),position);}
                }
                chapter(Integer.toString(isolated),position);
                return;
            }
            Matcher heading=CHAPTER.matcher(normalized);
            if(heading.find()&&(heading.end()==normalized.length()||line.length()<=110&&!line.endsWith("."))){
                chapter(heading.group(1),position);
                return;
            }
            if(line.length()<=110){
                String key=name(normalized);
                if(key!=null&&!normalized.startsWith("a lui ")&&
                    !key.matches("Kings|Samuel|Chronicles|Corinthians|Thessalonians|Timothy|Peter")){
                    if(historicalRunningTitle(normalized))runningTitle(key,line,position);
                    else start(key,line,position);
                    return;
                }
                if(!previousTitle.isEmpty()){
                    key=name(norm(previousTitle+" "+line));
                    if(key!=null){
                        start(key,previousTitle+" "+line,pendingPosition);
                        return;
                    }
                }
                if(active!=null&&normalized.equals("1")&&active.chapters.isEmpty()&&!active.label.matches(".*[()]$")){
                    chapter(normalized,position);
                    return;
                }
            }
            if(line.length()<75&&normalized.matches("^(?:(?:the )?book|cartea|evanghelia|epistola).*")){
                pendingTitle=line;
                pendingPosition=position;
            }
            if(line.length()>25||line.endsWith(".")&&line.indexOf(' ')>0)prose++;
            if(active!=null)active.body=prose-active.begin;
        }
        List<Entry> entries(){
            List<Section> books=new ArrayList<>();
            for(List<Section> options:sections.values()){
                Section best=null;
                for(Section section:options)
                    if(!section.chapters.isEmpty()&&section.body>0&&(best==null||
                        section.score()>best.score()))best=section;
                if(best!=null)books.add(best);
            }
            if(books.size()<2&&!(named&&books.size()==1))return Collections.emptyList();
            books.sort(Comparator.comparingInt(s->s.position));
            // In a complete Bible, recognized snippets before the opening book
            // are usually the contents, introduction or a running header.
            int opening=-1;
            for(int i=0;i<books.size();i++){
                if(books.get(i).key.equals("Genesis")){opening=i;break;}
            }
            if(opening>0&&books.size()-opening>=3)books=books.subList(opening,books.size());
            List<Entry> out=new ArrayList<>();
            for(int i=0;i<books.size();i++){
                Section book=books.get(i);
                int lower=i==0?-1:books.get(i-1).position;
                int upper=i+1<books.size()?books.get(i+1).position:Integer.MAX_VALUE;
                List<Entry> verified=new ArrayList<>(book.ordered());
                int start=book.position;
                for(Section run:sections.get(book.key)){
                    if(run==book||run.position<=lower||run.position>=upper||run.body==0)continue;
                    List<Entry> continuation=run.ordered();
                    if(continuation.isEmpty())continue;
                    if(run.position<start&&continuation.size()>=2&&
                        Integer.parseInt(continuation.get(continuation.size()-1).title)<Integer.parseInt(verified.get(0).title)){
                        verified.addAll(0,continuation);
                        start=run.position;
                    }else if(run.position>book.position){
                        for(Entry entry:continuation)if(entry.position<upper&&
                            Integer.parseInt(entry.title)>Integer.parseInt(verified.get(verified.size()-1).title))
                            verified.add(entry);
                    }
                }
                if(i==0&&book.key.equals("Genesis")&&!ambiguousOpening&&unassignedOpening!=null&&
                    verified.get(0).title.equals("2")&&start>unassignedOpening.position&&
                    verified.get(0).position-unassignedOpening.position<=400){
                    verified.add(0,unassignedOpening);
                    start=unassignedOpening.position;
                }
                out.add(new Entry(start,displayName(book),2,true));
                out.addAll(verified);
            }
            return out;
        }
        private String displayName(Section section){
            String[] parts=section.key.split(" ",2);
            String prefix=parts.length==1?"":parts[0]+" ";
            String base=parts[parts.length-1];
            if(romanian&&ROMANIAN.containsKey(base))return prefix+ROMANIAN.get(base);
            String original=section.label.trim();
            String simple=norm(original).replaceFirst("^(?:[1-5]|i{1,3}) ", "");
            if(NAMES.containsKey(simple)){
                String label=original.replaceFirst("(?iu)^(?:[1-5]|i{1,3}) ", "").trim();
                if(label.equals(label.toUpperCase(Locale.ROOT)))
                    label=label.substring(0,1)+label.substring(1).toLowerCase(Locale.ROOT);
                return prefix+label;
            }
            return section.key;
        }
        private static final class Section {
            final String key,label;
            final int position,begin;
            int body;
            final Map<Integer,Entry> chapters=new LinkedHashMap<>();
            List<Entry> ordered(){
                // Find the longest increasing sequence in source order. A bad
                // OCR heading between two real chapters cannot send a link backward.
                List<Entry> candidates=new ArrayList<>(chapters.values());
                int[] length=new int[candidates.size()],previous=new int[candidates.size()];
                int best=-1;
                for(int i=0;i<candidates.size();i++){
                    length[i]=1;previous[i]=-1;
                    for(int j=0;j<i;j++)if(Integer.parseInt(candidates.get(j).title)<Integer.parseInt(candidates.get(i).title)
                        &&length[j]+1>length[i]){
                        length[i]=length[j]+1;previous[i]=j;
                    }
                    if(best<0||length[i]>length[best]||length[i]==length[best]&&
                        Integer.parseInt(candidates.get(i).title)<Integer.parseInt(candidates.get(best).title))best=i;
                }
                List<Entry> order=new ArrayList<>();
                for(int i=best;i>=0;i=previous[i])order.add(candidates.get(i));
                Collections.reverse(order);
                return order;
            }
            long score(){return ordered().size()*10_000L+(chapters.containsKey(1)?5000:0)+Math.min(4999,body);}
            Section(String key,String label,int position,int begin){
                this.key=key;this.label=label;this.position=position;this.begin=begin;
            }
        }
    }

    private static final Pattern SCAN_CHAPTER=Pattern.compile(
        "(?iu)^c *a *p[. ]*([ivxlcdm1| ]{1,25}|[0-9]{1,3})[. ]*$");
    static int scanChapterNumber(String line){
        Matcher heading=SCAN_CHAPTER.matcher(norm(line.replace('|','I')));
        if(!heading.matches())return 0;
        String digits=heading.group(1).replace(" ","");
        if(digits.matches("[0-9]{1,3}")){
            int number=Integer.parseInt(digits);
            return number<=150?number:0;
        }
        String roman=digits.replace('1','i').toUpperCase(Locale.ROOT);
        return Bible.CANONICAL_ROMAN.matcher(roman).matches()?Bible.chapterNumber(roman.toLowerCase(Locale.ROOT)):0;
    }

    private static int characterAt(String passage,int remaining){
        for(int i=0;i<passage.length();i++)if(passage.charAt(i)>' '&&remaining--<=0)return i;
        return 0;
    }
    static int bibleChapterLabel(String text){
        int scan=scanChapterNumber(text);
        if(scan>0)return scan;
        Matcher match=Bible.CHAPTER.matcher(norm(Bible.joinRoman(text)));
        if(match.find())return Bible.chapterNumber(match.group(1));
        match=Bible.INLINE_CAP.matcher(norm(Bible.joinRoman(text)));
        return match.find()?Bible.chapterNumber(match.group(2)):0;
    }
    static boolean sirachFirstHalf(String text){
        return norm(text).replace(" ","").equals("intelepciunea");
    }
    static boolean sirachSecondHalf(String text){
        return norm(text).replace(" ","").matches("(?:lui)?i?isus(?:alui|lui)?sirah");
    }
    static final String SIRACH_TITLE="Înțelepciunea lui Isus a lui Sirah";
    static boolean bibleBookLabel(String text){
        return Bible.name(norm(text))!=null;
    }
    static String bibleBookKey(String text){return Bible.name(norm(text));}
    static String romanianBookTitle(String key){return Bible.ROMANIAN.get(key);}
    private static boolean historicalRunningTitle(String normalized){
        return normalized.matches("de ?la (?:mathei|matthei|matei|marco|marcu)|catr[ae] rimlea?ni");
    }
    static int bibleBookOpening(String text,String key){
        Matcher heading=Bible.INLINE_CAP.matcher(norm(Bible.joinRoman(text)));
        if(!heading.find()||!Objects.equals(key,Bible.name(heading.group(1))))return 0;
        return Bible.chapterNumber(heading.group(2));
    }
    private static final Pattern SPOKEN_HEADING=Pattern.compile(
        "(?iu)^(?:cap(?:itol(?:ul|o)?|itulo|it)?|chapter|chapitre)\\.?\\s+(?:[0-9]{1,3}|[ivxlcdm]{1,9})\\b[.:]?");
    private static final Pattern SPOKEN_INLINE=Pattern.compile(
        "(?iu)^(.{2,65}?)\\s+cap\\.?\\s+(?:[0-9]{1,3}|[ivxlcdm]{1,9})\\b[.:]?");
    static int bibleHeadingEnd(String text){
        if(text.isEmpty())return 0;
        if(scanChapterNumber(text)>0)return text.length();
        if(standaloneBibleHeading(text)||sirachFirstHalf(text)||sirachSecondHalf(text)||TESTAMENT.matcher(text).matches()||
            norm(text).matches("^(?:(?:the )?holy |sfanta |la sainte )?(?:bible|biblia|biblie)(?: (?:de la bucuresti|din bucuresti))?(?: [0-9]{4})?$"))return text.length();
        String joined=Bible.joinRoman(text);
        Matcher heading=SPOKEN_HEADING.matcher(joined);
        if(!heading.find()){
            heading=SPOKEN_INLINE.matcher(joined);
            if(!heading.find())return 0;
            String prefix=norm(heading.group(1)).replaceFirst("^\\d+ ", "");
            if(Bible.name(prefix)==null&&!Bible.NAMES.containsKey(prefix.replace(" ","")))return 0;
        }
        // The join can remove spaces inside a split Roman numeral.
        return heading.end()+text.length()-joined.length();
    }
    static boolean standaloneBibleHeading(String text){
        if(text.length()>110)return false;
        String normalized=norm(Bible.joinRoman(text));
        return Bible.CHAPTER.matcher(normalized).matches()||Bible.name(normalized)!=null;
    }

    static List<Entry> scan(String raw,List<String> passages){
        return scan(raw,passages,Collections.emptyMap());
    }
    static List<Entry> scan(String raw,List<String> passages,Map<String,Integer> markup){
        return scan(raw,passages,markup,null);
    }
    static List<Entry> scan(String raw,List<String> passages,Map<String,Integer> markup,
                            java.util.function.IntUnaryOperator pageAt){
        return scan(raw,passages,markup,pageAt,Collections.emptyMap());
    }
    static List<Entry> scan(String raw,List<String> passages,Map<String,Integer> markup,
                            java.util.function.IntUnaryOperator pageAt,Map<Integer,String> observedOpenings){
        if(passages.isEmpty())return Collections.emptyList();
        List<Entry> candidates=new ArrayList<>();
        int offset=0,toc=-1,back=-1;
        boolean hierarchy=false,bible=false;
        Bible scriptureIndex=new Bible(pageAt,observedOpenings);
        boolean hasChapters=Pattern.compile("(?imu)^[ \t]*(?:chapter|cap[ií]tulo|chapitre|capitolul|psalm|salmo)\\s+").matcher(raw).find();
        boolean numberedBooks=Pattern.compile("(?m)^ *1 *\\r?$").matcher(raw).find()&&Pattern.compile("(?m)^ *2 *\\r?$").matcher(raw).find();
        boolean hasVerses=Pattern.compile("(?m)^ *\\d{1,3}:2 +").matcher(raw).find();
        boolean roman=Pattern.compile("(?m)^ *II[.]? *$").matcher(raw).find()
            &&Pattern.compile("(?m)^ *I[.]? *$").matcher(raw).find();
        String scripture="",lastVerse="";
        for(String block:raw.replace("\r","").split("\\n\\s*\\n")){
            if(offset>=passages.size())break;
            int rowStart=0,partEnd=letters(passages.get(offset));
            String[] rows=block.split("\\n");
            for(int j=0;j<rows.length;j++){
                String line=SPACE.matcher(rows[j]).replaceAll(" ").trim();
                if(line.isEmpty())continue;
                // BreakIterator can split "1. Title", and long lines may wrap
                // without a space. Count only characters retained by Passages.
                while(partEnd<=rowStart){
                    if(++offset>=passages.size())return Collections.emptyList();
                    partEnd+=letters(passages.get(offset));
                }
                int index=offset;
                int inPassage=letters(passages.get(index))-(partEnd-rowStart);
                rowStart+=letters(line);
                line=line.replace('\u00a0',' ').trim();
                scriptureIndex.line(line,index,characterAt(passages.get(index),inPassage));
                Matcher verse=VERSE.matcher(line);
                if(verse.matches()&&(verse.group(1)==null||SCRIPTURE.matcher(verse.group(1)).matches())){
                    if(verse.group(1)!=null||bible||hasVerses){
                        String name=verse.group(1);
                        if(name!=null&&!name.equalsIgnoreCase(scripture)){
                            scripture=name;candidates.add(new Entry(index,name,2));lastVerse="";
                        }
                        String chapter=verse.group(2);
                        if(!chapter.equals(lastVerse))candidates.add(new Entry(index,scripture.isEmpty()?chapter:scripture+" "+chapter,3));
                        lastVerse=chapter;hierarchy=bible=true;
                    }
                    continue;
                }
                if(line.length()>170||LEADERS.matcher(line).matches())continue;
                if(line.endsWith(".")&&line.length()>20&&!markup.containsKey(line)
                    &&(EXPLICIT.matcher(line).matches()||DIVISION.matcher(line).matches()))continue;
                if(CONTENTS.matcher(line).matches()){if(toc<0&&index<Math.max(80,passages.size()/5))toc=index;continue;}
                if(BACK.matcher(line).matches()){
                    if(back<0&&(index>passages.size()/2||line.matches("(?iu)(bibliography|works cited|bibliograf[ií]a|references|referencias)[:.]?")&&!candidates.isEmpty()))back=index;
                    continue;
                }
                Integer tag=markup.get(line);
                Matcher full=BOOK_TITLE.matcher(line);
                Matcher md=LABEL.matcher(line),book=SCRIPTURE.matcher(full.matches()?full.group(1):line),sub=DECIMAL.matcher(line);
                if(md.matches()){
                    candidates.add(new Entry(index,md.group(2),md.group(1).length()+2));hierarchy=true;
                }else if(book.matches()&&(book.group(2)!=null||full.matches()||hasChapters||hasVerses||numberedBooks||tag!=null)){
                    if(!book.group(1).equalsIgnoreCase(scripture)){
                        scripture=book.group(1);lastVerse="";candidates.add(new Entry(index,scripture,2));
                    }
                    if(book.group(2)!=null){
                        lastVerse=book.group(2);candidates.add(new Entry(index,line,3));
                    }
                    hierarchy=bible=true;
                }else if(TESTAMENT.matcher(line).matches()||DIVISION.matcher(line).matches()&&!SOURCE.matcher(line).matches()){
                    candidates.add(new Entry(index,line,level(line)));hierarchy=true;
                }else if(roman&&ROMAN.matcher(line).matches()){
                    candidates.add(new Entry(index,line,3));hierarchy=true;
                }else if(tag!=null){
                    candidates.add(new Entry(index,line,tag+2));hierarchy=true;
                }else if(sub.matches()&&!line.endsWith(".")&&!SOURCE.matcher(line).matches()&&!CITATION.matcher(sub.group(2)).matches()){
                    candidates.add(new Entry(index,line,3+sub.group(1).split("[.]").length-1));hierarchy=true;
                }else{
                    if(line.matches("\\d{1,3}[.)]?")&&j+1<rows.length&&!bible)line+=" "+tidy(rows[j+1]);
                    if(bible&&line.matches("\\d{1,3}")){
                        lastVerse=line;candidates.add(new Entry(index,scripture+" "+line,3));
                    }else if(heading(line)&&(!bible||!NUMBER.matcher(line).matches())){
                        candidates.add(new Entry(index,line));
                        if(bible&&number(line)>0)lastVerse=""+number(line);
                    }
                }
            }
            if(rowStart>0){
                while(partEnd<rowStart){
                    if(++offset>=passages.size())return Collections.emptyList();
                    partEnd+=letters(passages.get(offset));
                }
                offset++;
            }
        }
        if(offset!=passages.size())return Collections.emptyList();
        List<Entry> scriptureEntries=scriptureIndex.entries();
        if(!scriptureEntries.isEmpty())return Collections.unmodifiableList(scriptureEntries);
        List<CapChapters.Entry> caps=CapChapters.scan(raw,passages);
        if(caps.size()>=2&&caps.stream().allMatch(e->!CapChapters.capNumber(e.title).isEmpty())){
            List<Entry> grouped=new ArrayList<>();
            for(CapChapters.Entry entry:caps)grouped.add(new Entry(entry.position,entry.title,3,entry.book));
            return Collections.unmodifiableList(grouped);
        }
        candidates.sort(Comparator.comparingInt(e->e.position));
        final int cutoff=back;
        if(cutoff>=0)candidates.removeIf(e->e.position>=cutoff);
        // Contents entries are usually a tightly packed run. Remove only the early
        // entries for which a matching title also occurs in the body.
        int boundary=-1;
        if(toc>=0){
            boundary=toc;
            for(Entry e:candidates){
                if(e.position<=toc)continue;
                if(e.position-boundary>6||e.position-toc>Math.max(35,Math.min(120,passages.size()/8)))break;
                boundary=e.position;
            }
        }
        // A short book can fit entirely inside the TOC window. A repeated first
        // heading after prose marks the start of the body, even with a changed subtitle.
        if(toc>=0){
            Set<String> seen=new HashSet<>();
            for(Entry e:candidates)if(e.position>toc&&e.position<=boundary){
                if(!seen.add(hierarchy?norm(e.title):key(e.title))){boundary=e.position-1;break;}
            }
        }
        if(toc>=0&&boundary>=0&&!candidates.isEmpty()&&boundary==candidates.get(candidates.size()-1).position)boundary=toc;
        if(hierarchy){
            List<Entry> result=new ArrayList<>();
            Set<String> later=new HashSet<>();
            for(Entry e:candidates)if(e.position>boundary)later.add(norm(e.title));
            for(Entry e:candidates){
                if(e.position<=boundary&&later.contains(norm(e.title)))continue;
                if(!result.isEmpty()){
                    Entry prev=result.get(result.size()-1);
                    if(prev.level==e.level&&prev.title.equalsIgnoreCase(e.title))continue;
                }
                result.add(e);
            }
            return Collections.unmodifiableList(result);
        }
        // A numbered chapter sequence must begin at one and move forward in the body.
        // Prefer title agreement with the early contents, not just a matching number.
        Map<Integer,List<Entry>> numbered=new TreeMap<>();
        Map<Integer,List<Entry>> contentsTitles=new HashMap<>();
        for(Entry e:candidates){
            int number=number(e.title);
            if(number<1)continue;
            if(e.position<=boundary)contentsTitles.computeIfAbsent(number,k->new ArrayList<>()).add(e);
            else numbered.computeIfAbsent(number,k->new ArrayList<>()).add(e);
        }
        List<Entry> sequence=new ArrayList<>();
        int previous=boundary;
        for(int num=1;num<=999;num++){
            List<Entry> options=numbered.get(num);
            if(options==null)continue;
            Entry best=null;int score=-1;
            for(Entry e:options){
                if(e.position<=previous)continue;
                int quality=EXPLICIT.matcher(e.title).matches()?2:0;
                List<Entry> titles=contentsTitles.get(num);
                if(titles!=null){
                    boolean match=false;
                    for(Entry title:titles)if(compatible(title.title,e.title)){match=true;break;}
                    if(!match)continue;
                    quality+=8;
                }
                // A gap is allowed only for a heading with strong independent evidence.
                int expected=sequence.isEmpty()?1:number(sequence.get(sequence.size()-1).title)+1;
                if(num!=expected&&quality==0)continue;
                if(quality>score){best=e;score=quality;}
            }
            if(best==null)continue;
            List<Entry> titles=contentsTitles.get(num);
            if(titles!=null)for(Entry title:titles)if(compatible(title.title,best.title)&&title.title.length()>best.title.length())best=new Entry(best.position,title.title);
            sequence.add(best);previous=best.position;
        }
        if(!sequence.isEmpty()){
            List<Entry> clean=new ArrayList<>(sequence);
            int first=sequence.get(0).position,last=sequence.get(sequence.size()-1).position;
            Set<String> seenFront=new HashSet<>();
            for(Entry e:candidates){
                if(e.position<=boundary||number(e.title)>0)continue;
                String title=norm(e.title);
                boolean front=title.matches("^(introduction|introduccion|prologue|prologo|preface|prefacio)( .*|$)");
                boolean end=title.matches("^(epilogue|epilogo|conclusion|afterword|acknowledgments|agradecimientos)( .*|$)");
                if((front&&e.position<first||end&&e.position>last||EXPLICIT.matcher(e.title).matches())&&seenFront.add(key(e.title)))clean.add(e);
            }
            clean.sort(Comparator.comparingInt(e->e.position));
            return Collections.unmodifiableList(clean);
        }
        Map<String,Entry> found=new LinkedHashMap<>();
        for(Entry e:candidates){
            if(number(e.title)>0&&!EXPLICIT.matcher(e.title).matches())continue;
            if(e.position<=boundary){
                boolean later=false;
                for(Entry other:candidates)if(other.position>boundary&&key(other.title).equals(key(e.title))){later=true;break;}
                if(later)continue;
            }
            // Never replace a real chapter with a later endnote of the same number.
            String k=key(e.title);
            if(!found.containsKey(k))found.put(k,e);
        }
        List<Entry> result=new ArrayList<>(found.values());
        result.sort(Comparator.comparingInt(e->e.position));
        List<Entry> unique=new ArrayList<>();
        for(Entry e:result)if(unique.isEmpty()||unique.get(unique.size()-1).position!=e.position)unique.add(e);
        return Collections.unmodifiableList(unique);
    }
}
