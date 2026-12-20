package app.folio;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import static app.folio.Reader.*;

/** Browse and apply the built-in offline visual collection. */
final class VisualGallery extends FolioScreen {
    final Reader r; LinearLayout content; boolean ready;
    VisualGallery(Reader r){super(r);this.r=r;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=r.box(true);root.setBackground(GlassUI.backdrop(r));r.pad(root,16,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left+r.dp(16),i.top+r.dp(12),i.right+r.dp(16),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label("Art & textures",25,INK,true));head.addView(r.actionButton("Back",this::dismiss,false));
        ScrollView scroll=new ScrollView(r);content=r.box(true);content.setGravity(Gravity.TOP);scroll.addView(content,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        ready=true;render();
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&ready)render();}
    void render(){
        content.removeAllViews();
        TextView intro=r.label("All 9 artworks and textures are included with Folio. Choose any preview below, even offline.",15,MUTED,false);r.pad(intro,0,8);content.addView(intro,-1,-2);
        content.addView(r.actionButton("Reset textures and artwork",()->{Ui.prefs().edit().remove("visualPaper").remove("visualArt").putString("visualBackdrop","").apply();dismiss();r.recreate();},false),-1,-2);
        for(boolean paper:new boolean[]{true,false}){
            TextView heading=r.label(paper?"Reading textures":"Library artwork",22,INK,true);r.pad(heading,0,14);content.addView(heading);
            for(VisualAssets.Item i:VisualAssets.ITEMS)if(i.paper==paper)card(i);
        }
    }
    void card(VisualAssets.Item item){
        LinearLayout card=r.box(true);r.pad(card,12,12);GlassUI.raised(r,card,24);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=r.dp(10);content.addView(card,lp);
        boolean active=item.id.equals(Ui.prefs().getString(item.paper?"visualPaper":"visualArt",""))||item.id.equals(Ui.prefs().getString("visualBackdrop",""));
        card.addView(r.label(item.name+(active?" · Active":""),19,INK,true));
        Bitmap image=VisualAssets.bitmap(r,item);
        if(image!=null){
            ImageView thumb=new ImageView(r);thumb.setImageBitmap(image);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);thumb.setContentDescription(item.name);thumb.setBackground(GlassUI.solid(r,Color.WHITE,16));thumb.setClipToOutline(true);card.addView(thumb,-1,r.dp(132));
            card.addView(r.actionButton(item.paper?"Use as reading paper":"Use on Home",()->{
                Ui.prefs().edit().putString(item.paper?"visualPaper":"visualArt",item.id).apply();
                if(item.paper&&r.n!=null){r.n.prefs.edit().putInt("pageTheme",1).putBoolean("night",false).putBoolean("paperTexture",true).apply();}
                dismiss();r.recreate();
            },true),-1,-2);
            card.addView(r.actionButton("Use as subtle app background",()->{Ui.prefs().edit().putString("visualBackdrop",item.id).putBoolean("visualBackdropChosen",true).apply();dismiss();r.recreate();},false),-1,-2);
        }else{
            TextView missing=r.label("This built-in image is missing from this build. Update Folio to restore it.",14,MUTED,false);r.pad(missing,0,8);card.addView(missing,-1,-2);
        }
        TextView credit=r.label(item.credit+" · "+item.license,14,MUTED,false);r.pad(credit,0,6);card.addView(credit);
        TextView source=r.label("Original & license ›",13,MUTED,true);r.pad(source,4,8);source.setFocusable(true);source.setOnClickListener(v->Discover.openExternal(r,item.source()));card.addView(source,-1,-2);
    }
}
