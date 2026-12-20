package app.folio;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.View;

/** Native, contrast-safe themed surfaces shared by screens and preview. */
final class GlassUI {
    static int onAccent(){return Themes.dark()?0xff211c17:Color.WHITE;}
    static boolean enabled(){return Themes.current().glass;}
    static boolean shadows(){return Themes.current().shadows;}
    static boolean blur(){return Themes.current().blur&&enabled();}
    static int accent(){return Themes.current().accent;}
    static int tint(){return Themes.dark()?0xff493b30: Themes.neutral(Themes.current())?0xfff0f0f2:Themes.mix(accent(),Color.WHITE,.91f);}
    static int deep(){return Themes.dark()?accent(): Themes.neutral(Themes.current())?Reader.INK:Themes.mix(accent(),Color.BLACK,.18f);}
    static boolean compact(){return Themes.current().compact;}
    static GradientDrawable solid(Reader r,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(r.dp(Math.min(radius,18)));return d;
    }
    static GradientDrawable gradient(Reader r,int radius,int... colors){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);
        d.setCornerRadius(r.dp(Math.min(radius,18)));return d;
    }
    private static String backdropId="";
    private static android.graphics.Bitmap backdropBitmap;
    static Drawable backdrop(Reader r){
        GradientDrawable base=backdrop(r,Themes.current());
        String id=Ui.prefs().getString("visualBackdrop","");
        VisualAssets.Item item=VisualAssets.get(id);
        if(item==null||!VisualAssets.installed(r,item))return base;
        if(!id.equals(backdropId)||backdropBitmap==null){backdropBitmap=VisualAssets.bitmap(r,item);backdropId=id;}
        if(backdropBitmap==null)return base;
        BitmapDrawable photo=new BitmapDrawable(r.getResources(),backdropBitmap);
        photo.setGravity(android.view.Gravity.FILL);photo.setAlpha("openbook".equals(id)?13:22);
        return new LayerDrawable(new Drawable[]{base,photo});
    }
    static GradientDrawable backdrop(Reader r,Themes.Theme t){return Themes.neutral(t)?solid(r,Color.WHITE,0):gradient(r,0,t.start,t.end);}
    static int radius(Themes.Theme t,int requested){return Math.max(0,Math.min(24,t.radius+requested-22));}
    static int alpha(int color,int opacity){return (Math.round(opacity*255/100f)<<24)|(color&0xffffff);}
    static GradientDrawable themed(Reader r,Themes.Theme t,boolean primary,int requested){
        int radius=radius(t,requested);
        if(primary){
            return solid(r,t.accent,radius);
        }
        if(Themes.neutral(t)){
            GradientDrawable d=t.glass?gradient(r,radius,0xffffffff,0xfff5f5f7,0xffededf0):solid(r,t.surface,radius);
            d.setStroke(Math.max(1,r.dp(1)),0xffe2e2e5);return d;
        }
        GradientDrawable d=t.glass?gradient(r,radius,alpha(Themes.mix(t.surface,Color.WHITE,.6f),Math.max(95,Math.min(100,t.opacity+10))),alpha(t.surface,Math.max(88,t.opacity)),alpha(Themes.mix(t.surface,t.end,.25f),Math.max(88,t.opacity))):solid(r,t.surface,radius);
        d.setStroke(Math.max(1,r.dp(1)),Themes.mix(t.surface,Reader.INK,.09f));return d;
    }
    static GradientDrawable surface(Reader r,int color,int radius){
        if(radius<12)return solid(r,color,radius);
        Themes.Theme t=Themes.current();
        if(Themes.dark()&&color==Reader.INK)return solid(r,0xff493b30,radius);
        if(color==Reader.INK)return themed(r,t,true,radius);
        if(color==Reader.MINT||color==Reader.PAPER||color==Color.WHITE)return themed(r,t,false,radius);
        return solid(r,color,radius);
    }
    /** Menus must never reveal readable text from the window below, even when blur is unavailable. */
    static GradientDrawable menu(Reader r){
        Themes.Theme t=Themes.current();
        if(Themes.neutral(t))return solid(r,0xfffcfcfc,24);
        if(!t.glass)return solid(r,t.surface,24);
        GradientDrawable d=gradient(r,28,0xffffffff,Themes.mix(t.surface,Color.WHITE,.58f),Themes.mix(t.end,Color.WHITE,.7f));
        d.setStroke(r.dp(1),0xffffffff);return d;
    }
    static GradientDrawable tile(Reader r,String icon){
        Themes.Theme t=Themes.current();
        if(Themes.neutral(t)||!t.glass)return themed(r,t,false,24);
        int tint=Themes.mix(t.surface,t.accent,.035f);
        if(icon.equals("Search")||icon.equals("Translate"))tint=Themes.mix(tint,t.end,.45f);
        GradientDrawable d=gradient(r,radius(t,24),alpha(Themes.mix(t.surface,Color.WHITE,.65f),Math.max(95,Math.min(100,t.opacity+10))),alpha(tint,Math.max(88,t.opacity)),alpha(t.surface,Math.max(88,t.opacity)));
        d.setStroke(r.dp(1),0xfaffffff);return d;
    }
    static void raised(Reader r,View v,int radius){v.setBackground(surface(r,Color.WHITE,radius));v.setElevation(shadows()?r.dp(3):0);}
    static void screen(Reader r,View root){
        if(root.getBackground() instanceof ColorDrawable){
            int color=((ColorDrawable)root.getBackground()).getColor();
            if(color==Reader.PAPER||color==Color.WHITE)root.setBackground(backdrop(r));
        }
    }
    static void floatBar(Reader r,View view){
        if(Themes.neutral(Themes.current())){GradientDrawable d=themed(r,Themes.current(),false,30);d.setStroke(Math.max(1,r.dp(1)),0xffe4e4e7);view.setBackground(d);view.setElevation(shadows()?r.dp(5):0);}
        else{raised(r,view,30);view.setElevation(shadows()?r.dp(5):0);}
        view.setTag(LiquidSurface.TAG);
    }
    static GradientDrawable quiet(Reader r){return solid(r,0x00000000,10);}
    static GradientDrawable separator(Reader r){return solid(r,Themes.mix(Themes.current().surface,Reader.INK,.13f),0);}
    static void pressMotion(View v){
        if(!FolioMotion.enabled()){v.setStateListAnimator(null);v.setScaleX(1);v.setScaleY(1);return;}
        android.animation.StateListAnimator states=new android.animation.StateListAnimator();
        android.animation.AnimatorSet down=new android.animation.AnimatorSet();
        down.playTogether(android.animation.ObjectAnimator.ofFloat(v,"scaleX",.97f),android.animation.ObjectAnimator.ofFloat(v,"scaleY",.97f));down.setDuration(85);
        android.animation.AnimatorSet up=new android.animation.AnimatorSet();
        up.playTogether(android.animation.ObjectAnimator.ofFloat(v,"scaleX",1f),android.animation.ObjectAnimator.ofFloat(v,"scaleY",1f));up.setDuration(170);
        up.setInterpolator(new android.view.animation.DecelerateInterpolator());
        states.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_enabled},down);states.addState(new int[]{},up);v.setStateListAnimator(states);
    }
    static RippleDrawable ripple(Reader r,GradientDrawable background){return new RippleDrawable(ColorStateList.valueOf((accent()&0xffffff)|0x28000000),background,null);}
}
