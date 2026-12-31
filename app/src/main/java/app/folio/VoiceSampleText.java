package app.folio;

/** Stable native-language comparison passages for downloaded voice packs. */
final class VoiceSampleText {
    static String forLanguage(String lang){
        switch(lang){
            case "es":return "Cuando abrió la ventana, una brisa suave llenó la habitación. ¿Qué aventuras le esperaban hoy?";
            case "pt":return "Quando abriu a janela, uma brisa suave entrou no quarto. Que aventuras o esperavam hoje?";
            case "fr":return "Elle ouvrit la fenêtre. Une brise légère traversa la pièce. Que lui réservait cette journée ?";
            case "it":return "Aprì la finestra e una brezza leggera entrò nella stanza. Che cosa sarebbe successo oggi?";
            case "ro":return "Dimineața era liniștită. Ce aventuri o așteptau astăzi? Ce bucurie să fie din nou acasă!";
            case "ar":return "كان الصباح هادئًا. فتحت النافذة وابتسمت حين شعرت بالنسيم اللطيف.";
            case "de":return "Der Morgen war still. Sie öffnete das Fenster und lächelte im sanften Wind.";
            case "ru":return "Утро было тихим. Она открыла окно и улыбнулась, почувствовав лёгкий ветер.";
            case "hi":return "सुबह बहुत शांत थी। उसने खिड़की खोली और हल्की हवा महसूस करके मुस्कराई।";
            case "zh":return "那是一个宁静的早晨。她打开窗户，感受着微风，露出了微笑。";
            case "en":return "She opened the window and felt the gentle morning breeze. What adventures would today bring?";
            case "ca":return "El matí era tranquil. Va obrir la finestra i va somriure en sentir la brisa suau.";
            case "cs":return "Ráno bylo klidné. Otevřela okno a usmála se, když ucítila jemný vánek.";
            case "cy":return "Roedd y bore yn dawel. Agorodd hi'r ffenest a gwenu wrth deimlo'r awel fwyn.";
            case "da":return "Morgenen var stille. Hun åbnede vinduet og smilede, da hun mærkede den milde brise.";
            case "el":return "Το πρωί ήταν ήσυχο. Άνοιξε το παράθυρο και χαμογέλασε καθώς ένιωσε το απαλό αεράκι.";
            case "fa":return "صبح آرامی بود. پنجره را باز کرد و با احساس نسیم ملایم لبخند زد.";
            case "fi":return "Aamu oli rauhallinen. Hän avasi ikkunan ja hymyili tuntiessaan lempeän tuulen.";
            case "hu":return "Csendes volt a reggel. Kinyitotta az ablakot, és elmosolyodott a lágy szellőben.";
            case "id":return "Pagi itu tenang. Ia membuka jendela dan tersenyum saat merasakan angin sepoi-sepoi.";
            case "is":return "Morguninn var kyrr. Hún opnaði gluggann og brosti þegar hún fann mildan andvarann.";
            case "ja":return "静かな朝だった。彼女は窓を開け、優しい風を感じて微笑んだ。";
            case "ka":return "დილა მშვიდი იყო. მან ფანჯარა გააღო და ნაზი ნიავის შეგრძნებაზე გაიღიმა.";
            case "kk":return "Таң тыныш еді. Ол терезені ашып, самал желді сезгенде жымиып қойды.";
            case "ko":return "고요한 아침이었다. 그녀는 창문을 열고 부드러운 바람을 느끼며 미소 지었다.";
            case "lb":return "De Muere war roueg. Si huet d'Fënster opgemaach a gelaacht, wéi si de liichte Wand gespuert huet.";
            case "lv":return "Rīts bija kluss. Viņa atvēra logu un pasmaidīja, sajūtot maigu vēju.";
            case "ne":return "बिहानी शान्त थियो। उनले झ्याल खोलेर हल्का हावा महसुस गर्दा मुस्कुराइन्।";
            case "nl":return "De ochtend was stil. Ze opende het raam en glimlachte toen ze de zachte bries voelde.";
            case "no":case "nb":case "nn":return "Morgenen var stille. Hun åpnet vinduet og smilte da hun kjente den milde brisen.";
            case "pl":return "Poranek był spokojny. Otworzyła okno i uśmiechnęła się, czując delikatny wiatr.";
            case "sk":return "Ráno bolo pokojné. Otvorila okno a usmiala sa, keď zacítila jemný vánok.";
            case "sl":return "Jutro je bilo mirno. Odprla je okno in se nasmehnila, ko je začutila nežen vetrič.";
            case "sr":return "Јутро је било мирно. Отворила је прозор и насмешила се када је осетила благи поветарац.";
            case "sv":return "Morgonen var stilla. Hon öppnade fönstret och log när hon kände den milda brisen.";
            case "sw":return "Asubuhi ilikuwa tulivu. Alifungua dirisha na kutabasamu aliposikia upepo mwanana.";
            case "tr":return "Sabah sakindi. Pencereyi açtı ve hafif esintiyi hissedince gülümsedi.";
            case "uk":return "Ранок був тихий. Вона відчинила вікно й усміхнулася, відчувши легкий вітерець.";
            case "vi":return "Buổi sáng thật yên tĩnh. Cô mở cửa sổ và mỉm cười khi cảm nhận làn gió nhẹ.";
            default:return null;
        }
    }
}
