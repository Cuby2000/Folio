package app.folio;

import android.graphics.Color;
import java.util.*;
import org.json.*;

/** Versioned appearance preferences. Reading paper, font and progress are separate. */
final class Themes {
    static final String ACTIVE="uiTheme", SAVED="savedUiThemes";
    static final class Theme {
        final String id,name;
        final int accent,start,end,surface,radius,opacity;
        final boolean shadows,blur,glass,compact;
        Theme(String id,String name,int accent,int start,int end,int surface,int radius,int opacity,boolean shadows,boolean blur,boolean glass,boolean compact){
            this.id=id;this.name=name;boolean dark="nocturne".equals(id);
            this.accent=dark?accent:darkEnough(accent);
            this.start=dark?start:lightEnough(start);
            this.end=dark?end:lightEnough(end);
            this.surface=dark?surface:lightEnough(surface);
            this.radius=Math.max(0,Math.min(36,radius));this.opacity=Math.max(88,Math.min(100,opacity));this.shadows=shadows;this.blur=blur;this.glass=glass;this.compact=compact;
        }
        JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("name",name).put("accent",accent).put("start",start).put("end",end).put("surface",surface).put("radius",radius).put("opacity",opacity).put("shadows",shadows).put("blur",blur).put("glass",glass).put("compact",compact);}
        static Theme from(JSONObject o)throws JSONException{
            String id=o.getString("id"),name=o.getString("name").trim();
            if(!id.matches("[a-zA-Z0-9-]{1,64}")||name.isEmpty()||name.length()>64)throw new JSONException("Invalid theme");
            return new Theme(id,name,o.getInt("accent"),o.getInt("start"),o.getInt("end"),o.getInt("surface"),o.getInt("radius"),o.getInt("opacity"),o.optBoolean("shadows",true),o.optBoolean("blur",false),o.optBoolean("glass",true),o.optBoolean("compact",false));
        }
    }
    static Theme preset(String id,String name,int accent,int a,int b,int card,int radius,int opacity,boolean shadow,boolean blur,boolean glass,boolean compact){
        return new Theme(id,name,accent,a,b,card,radius,opacity,shadow,blur,glass,compact);
    }
    static List<Theme> presets(){return Arrays.asList(
        preset("nocturne","Nocturne · warm black",0xfff3cf9d,0xff282422,0xff181718,0xff302b29,16,100,true,false,false,true),
        preset("glass","System light · Liquid glass",0xff005fc7,0xffffffff,0xffffffff,0xfff5f5f7,16,92,true,true,true,false),
        preset("editorial","Editorial · paper and ink",0xff29564c,0xfff8f5ee,0xfff8f5ee,0xfffffcf6,10,100,false,false,false,false),
        preset("classic","System light · Flat",0xff005fc7,0xffffffff,0xffffffff,0xfff5f5f7,12,100,false,false,false,false),
        preset("library","Old library",0xff69442d,0xfff4e9d4,0xffe9d8b6,0xfffff5e5,15,100,true,false,false,false),
        preset("ocean","Ocean glass",0xff20537c,0xffe0f2fa,0xffdce7f9,0xfff3faff,16,92,true,true,true,false),
        preset("rose","Rose quartz",0xff843e60,0xfffce7ed,0xffe9e3fa,0xfffff4f7,18,94,true,true,true,false),
        preset("forest","Forest",0xff32583a,0xffe5efda,0xffdce8df,0xfff2f7e8,20,95,true,false,true,false),
        preset("minimal","Minimal",0xff343434,0xfff7f7f7,0xffffffff,0xffffffff,4,100,false,false,false,true),
        preset("lavender","Lavender",0xff5a438a,0xfff1eaff,0xffe2e6f9,0xfffaf6ff,16,94,true,true,true,false),
        preset("sunset","Sunset",0xff8b462f,0xffffe9d6,0xfff8e1e8,0xfffff5eb,24,90,true,false,true,false),
        preset("contrast","High contrast",0xff111111,0xffffffff,0xffffffff,0xffffffff,8,100,false,false,false,false)
    );}
    static List<Theme> saved(){
        ArrayList<Theme> out=new ArrayList<>();
        try{JSONArray a=new JSONArray(Ui.prefs().getString(SAVED,"[]"));for(int i=0;i<Math.min(40,a.length());i++)try{out.add(Theme.from(a.getJSONObject(i)));}catch(Exception ignored){}}catch(Exception ignored){}
        return out;
    }
    private static Theme cached;
    static Theme current(){if(cached==null)cached=loadCurrent();return cached;}
    private static Theme loadCurrent(){
        String id=Ui.prefs().getString(ACTIVE,"nocturne");
        for(Theme t:presets())if(t.id.equals(id))return t;
        for(Theme t:saved())if(t.id.equals(id))return t;
        return presets().get(0);
    }
    static boolean dark(){return "nocturne".equals(current().id);}
    static boolean neutral(Theme t){return "glass".equals(t.id)||"classic".equals(t.id);}
    static boolean apply(Theme t){boolean ok=Ui.prefs().edit().putString(ACTIVE,t.id).putBoolean("glassInterface",t.glass).commit();if(ok)cached=t;return ok;}
    static boolean save(Theme t){
        List<Theme> all=saved();all.removeIf(x->x.id.equals(t.id));if(all.size()>=40)return false;all.add(t);return write(all);
    }
    static boolean remove(String id){List<Theme> all=saved();all.removeIf(t->t.id.equals(id));return write(all);}
    static boolean write(List<Theme> all){try{JSONArray a=new JSONArray();for(Theme t:all)a.put(t.json());boolean ok=Ui.prefs().edit().putString(SAVED,a.toString()).commit();if(ok)cached=null;return ok;}catch(JSONException e){return false;}}
    static int mix(int a,int b,float f){f=Math.max(0,Math.min(1,f));return Color.rgb(Math.round(Color.red(a)*(1-f)+Color.red(b)*f),Math.round(Color.green(a)*(1-f)+Color.green(b)*f),Math.round(Color.blue(a)*(1-f)+Color.blue(b)*f));}
    static int darkEnough(int c){c|=0xff000000;while(Color.luminance(c)>.17f)c=mix(c,Color.BLACK,.08f);return c;}
    static int lightEnough(int c){c|=0xff000000;while(Color.luminance(c)<.68f)c=mix(c,Color.WHITE,.1f);return c;}
    static String hex(int c){return String.format(Locale.ROOT,"#%06X",c&0xffffff);}
}
