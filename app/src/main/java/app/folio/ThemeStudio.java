package app.folio;

import android.graphics.Color;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

/** Browse presets and edit a draft without changing the current app until Apply. */
final class ThemeStudio extends FolioScreen {
    final Reader r;LinearLayout content;boolean editing;
    ThemeStudio(Reader r){super(r);this.r=r;}
    @Override protected void onCreate(Bundle b){super.onCreate(b);setCanceledOnTouchOutside(false);gallery();}
    LinearLayout page(String title,Runnable back){
        LinearLayout root=r.box(true);root.setBackground(GlassUI.backdrop(r));r.pad(root,16,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left+r.dp(16),i.top+r.dp(12),i.right+r.dp(16),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label(title,26,INK,true));head.addView(r.actionButton("Back",back,false));
        ScrollView scroll=new ScrollView(r);content=r.box(true);content.setGravity(Gravity.TOP);scroll.addView(content,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);return root;
    }
    void space(LinearLayout p,int h){p.addView(new Space(r),1,r.dp(h));}
    LinearLayout preview(Themes.Theme t){
        int foreground=t.id.equals("nocturne")?Color.WHITE:Color.BLACK;LinearLayout card=r.box(true);r.pad(card,12,12);card.setBackground(GlassUI.gradient(r,20,t.start,t.end));
        TextView brand=r.label("Folio",25,Themes.mix(t.accent,Color.BLACK,.15f),true);brand.setTypeface(r.display);card.addView(brand);
        TextView subtitle=r.label("Read · Listen · Discover",13,foreground,false);card.addView(subtitle);space(card,8);
        LinearLayout pair=r.box(false);card.addView(pair,-1,-2);
        for(String word:new String[]{"My library","Find books"}){
            TextView tile=r.label(word,14,foreground,true);tile.setGravity(Gravity.CENTER);tile.setBackground(GlassUI.themed(r,t,false,24));r.pad(tile,5,t.compact?7:13);tile.setElevation(t.shadows?r.dp(2):0);r.flex(pair,tile);if(word.equals("My library"))pair.addView(new Space(r),r.dp(7),1);
        }
        space(card,7);TextView button=r.label("Continue reading",15,t.id.equals("nocturne")?Color.BLACK:Color.WHITE,true);button.setGravity(Gravity.CENTER);button.setBackground(GlassUI.themed(r,t,true,22));r.pad(button,6,12);button.setElevation(t.shadows?r.dp(2):0);card.addView(button,-1,-2);
        space(card,7);TextView nav=r.label("Home   Library   Discover   Notes",12,foreground,true);nav.setGravity(Gravity.CENTER);nav.setBackground(GlassUI.themed(r,t,false,30));r.pad(nav,4,10);card.addView(nav,-1,-2);
        return card;
    }
    void gallery(){
        editing=false;
        LinearLayout root=page("Theme studio",this::dismiss);
        content.addView(r.label("Make Folio your own. Preview a design, apply it, or create a new one.",16,MUTED,false));space(content,10);
        content.addView(r.actionButton("Create my own theme",()->editor(Themes.current(),false),true),-1,-2);
        content.addView(r.actionButton("Art & textures",()->{dismiss();r.visuals();},false),-1,-2);
        space(content,12);content.addView(r.label("Ready-made designs",21,INK,true));
        for(Themes.Theme t:Themes.presets())entry(t,false);
        space(content,14);content.addView(r.label("My saved designs",21,INK,true));
        List<Themes.Theme> saved=Themes.saved();if(saved.isEmpty())content.addView(r.label("Your custom designs will appear here.",15,MUTED,false));for(Themes.Theme t:saved)entry(t,true);
        space(content,14);content.addView(r.actionButton("Reset to Liquid glass",()->apply(Themes.presets().get(0)),false),-1,-2);
    }
    void entry(Themes.Theme t,boolean custom){
        space(content,10);LinearLayout item=r.box(true);r.pad(item,10,10);GlassUI.raised(r,item,24);content.addView(item,-1,-2);
        item.addView(r.label(t.name+(t.id.equals(Themes.current().id)?" · Active":""),19,INK,true));
        space(item,7);item.addView(preview(t),-1,-2);space(item,7);
        LinearLayout actions=r.box(false);item.addView(actions,-1,-2);
        r.flex(actions,r.actionButton("Apply",()->apply(t),true));actions.addView(new Space(r),r.dp(6),1);r.flex(actions,r.actionButton(custom?"Edit":"Customize",()->editor(t,custom),false));
        if(custom)item.addView(r.actionButton("Delete saved design",()->new FolioSheet.Builder(r).setTitle("Delete "+t.name+"?").setMessage("Only the saved design will be removed. Books and notes are unchanged.").setPositiveButton("Delete",(d,i)->{
            if(t.id.equals(Themes.current().id)){Ui.notifyUser("Apply another design before deleting this one.");return;}if(Themes.remove(t.id))gallery();else Ui.notifyUser("Could not remove design.");
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show(),false),-1,-2);
    }
    void apply(Themes.Theme t){
        if(!Themes.apply(t)){Ui.notifyUser("Could not save appearance.");return;}
        dismiss();r.recreate();
    }
    EditText name;EditText[] colors;SeekBar rounding,opacity;Switch glass,shadow,blur,compact;LinearLayout sample;TextView status,roundValue,opacityValue;
    Themes.Theme draft(Themes.Theme original,String id){
        int[] c=new int[4];
        for(int i=0;i<4;i++){String text=colors[i].getText().toString().trim();if(!text.matches("#[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Enter colors as #RRGGBB.");c[i]=Color.parseColor(text);}
        String title=name.getText().toString().trim();if(title.isEmpty()||title.length()>64)throw new IllegalArgumentException("Enter a design name of 1–64 characters.");
        return new Themes.Theme(id,title,c[0],c[1],c[2],c[3],rounding.getProgress(),opacity.getProgress()+88,shadow.isChecked(),blur.isChecked(),glass.isChecked(),compact.isChecked());
    }
    void editor(Themes.Theme t,boolean custom){
        editing=true;
        LinearLayout root=page("Design your theme",this::discard);
        name=Controls.input(r);name.setSingleLine(true);name.setText(custom?t.name:t.name+" — my design");content.addView(r.label("Design name",16,INK,true));content.addView(name,-1,-2);
        space(content,10);content.addView(r.label("Live preview",20,INK,true));sample=r.box(true);content.addView(sample,-1,-2);
        status=r.label("Menus stay solid for readability. Glass opacity controls floating surfaces only; live blur appears in the app.",14,MUTED,false);content.addView(status,-1,-2);
        colors=new EditText[4];String[] labels={"Accent / buttons","Background start","Background end","Card surface"};int[] values={t.accent,t.start,t.end,t.surface};
        for(int i=0;i<4;i++){
            final int index=i;space(content,12);content.addView(r.label(labels[i],17,INK,true));
            colors[i]=Controls.input(r);colors[i].setSingleLine(true);colors[i].setText(Themes.hex(values[i]));content.addView(colors[i],-1,-2);
            LinearLayout swatches=r.box(false);content.addView(swatches,-1,-2);
            int[] palette=i==0?new int[]{0xff245843,0xff20537c,0xff843e60,0xff69442d,0xff5a438a,0xff202020}:new int[]{0xffffffff,0xfff6efe0,0xffdce7f9,0xfffce7ed,0xffe5efda,0xffe9e3fa};
            for(int color:palette){TextView sw=r.label("",16,INK,true);sw.setContentDescription("Choose "+Themes.hex(color));sw.setBackground(GlassUI.solid(r,color,12));sw.setMinHeight(r.dp(48));sw.setFocusable(true);sw.setOnClickListener(v->colors[index].setText(Themes.hex(color)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,r.dp(48),1);lp.setMargins(r.dp(3),r.dp(5),r.dp(3),r.dp(5));swatches.addView(sw,lp);}
        }
        rounding=new SeekBar(r);rounding.setMax(36);rounding.setProgress(t.radius);roundValue=r.label("",16,INK,true);content.addView(roundValue);content.addView(rounding,-1,r.dp(48));
        opacity=new SeekBar(r);opacity.setMax(12);opacity.setProgress(t.opacity-88);opacityValue=r.label("",16,INK,true);content.addView(opacityValue);content.addView(opacity,-1,r.dp(48));
        glass=toggle("Glass gradients and transparency",t.glass);shadow=toggle("Soft shadows",t.shadows);blur=toggle("Live glass blur on floating controls",t.blur);compact=toggle("Compact home tiles",t.compact);
        Runnable update=()->{
            roundValue.setText("Corner roundness · "+rounding.getProgress());opacityValue.setText("Floating glass opacity · "+(opacity.getProgress()+65)+"%");
            opacity.setEnabled(glass.isChecked());blur.setEnabled(glass.isChecked());
            try{Themes.Theme d=draft(t,t.id);sample.removeAllViews();sample.addView(preview(d),-1,-2);
                String adjusted=(!Themes.hex(d.accent).equalsIgnoreCase(colors[0].getText().toString().trim())||!Themes.hex(d.start).equalsIgnoreCase(colors[1].getText().toString().trim())||!Themes.hex(d.end).equalsIgnoreCase(colors[2].getText().toString().trim())||!Themes.hex(d.surface).equalsIgnoreCase(colors[3].getText().toString().trim()))?" · Some colors adjusted for contrast":"";
                status.setText("Preview"+adjusted);
            }catch(IllegalArgumentException e){status.setText(e.getMessage());}
        };
        for(EditText field:colors)Notebook.watch(field,update);Notebook.watch(name,update);
        SeekBar.OnSeekBarChangeListener change=new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean user){update.run();}};
        rounding.setOnSeekBarChangeListener(change);opacity.setOnSeekBarChangeListener(change);
        for(Switch s:new Switch[]{glass,shadow,blur,compact})s.setOnCheckedChangeListener((v,on)->update.run());update.run();
        space(content,12);content.addView(r.actionButton("Save as new design and apply",()->save(t,false),true),-1,-2);
        if(custom)content.addView(r.actionButton("Update saved design and apply",()->save(t,true),false),-1,-2);
        space(content,12);
    }
    void discard(){new FolioSheet.Builder(r).setTitle("Discard unsaved changes?").setPositiveButton("Discard",(d,i)->gallery()).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();}
    @Override public void onBackPressed(){if(editing)discard();else dismiss();}
    Switch toggle(String label,boolean value){Switch s=Controls.toggle(r);s.setText(label);s.setTextColor(INK);s.setTextSize(16);s.setChecked(value);s.setMinHeight(r.dp(56));content.addView(s,-1,-2);return s;}
    void save(Themes.Theme original,boolean replace){
        try{Themes.Theme t=draft(original,replace?original.id:UUID.randomUUID().toString());if(!Themes.save(t)){Ui.notifyUser("Could not save design. You can keep up to 40 custom themes.");return;}apply(t);}
        catch(IllegalArgumentException e){Ui.notifyUser(e.getMessage());}
    }
}
