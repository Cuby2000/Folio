package app.folio;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.View;
import android.view.ViewGroup;

/** Android-native approximation of frosted glass. No screenshot capture or continuous GPU blur. */
final class GlassUI {
    static final int GREEN=0xff245843, DEEP=0xff173e30, TINT=0xffdcece3;
    static boolean enabled(){return Ui.prefs().getBoolean("glassInterface",true);}
    static GradientDrawable solid(Reader r,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(r.dp(radius));return d;
    }
    static GradientDrawable gradient(Reader r,int radius,int... colors){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);
        d.setCornerRadius(r.dp(radius));return d;
    }
    static GradientDrawable backdrop(Reader r){
        if(!enabled())return solid(r,Reader.PAPER,0);
        return gradient(r,0,0xfff6efe0,0xffe8f0e9,0xffe7ecf4,0xfff9f1e5);
    }
    static GradientDrawable surface(Reader r,int color,int radius){
        if(!enabled()||radius<12)return solid(r,color,radius);
        GradientDrawable d;
        if(color==Reader.INK){
            d=gradient(r,Math.max(radius,22),0xff34654f,GREEN,DEEP);
            d.setStroke(r.dp(1),0xff4e7963);
        }else if(color==Reader.MINT||color==Reader.PAPER||color==Color.WHITE){
            d=gradient(r,Math.max(radius,20),0xfaffffff,0xdff7f8f5,0xe8e9efec);
            d.setStroke(r.dp(1),0xeaffffff);
        }else return solid(r,color,radius);
        return d;
    }
    static GradientDrawable tile(Reader r,String icon){
        if(!enabled()){GradientDrawable d=solid(r,Color.WHITE,16);d.setStroke(r.dp(1),0xffd5dce3);return d;}
        int tint;
        switch(icon){
            case "Library":case "Voice":case "Saved audio":tint=0xdce1efe0;break;
            case "Translate":case "Search":tint=0xdde3e9f7;break;
            case "Text":case "Article":tint=0xe3f3e8d5;break;
            default:tint=0xdcece5f0;break;
        }
        GradientDrawable d=gradient(r,24,0xfbffffff,tint,0xe8ffffff);
        d.setStroke(r.dp(1),0xfaffffff);return d;
    }
    static void raised(Reader r,View v,int radius){
        v.setBackground(surface(r,Color.WHITE,radius));
        if(enabled())v.setElevation(r.dp(3));
    }
    static void screen(Reader r,View root){
        if(enabled()&&root.getBackground() instanceof ColorDrawable){
            int color=((ColorDrawable)root.getBackground()).getColor();
            if(color==Reader.PAPER||color==Color.WHITE)root.setBackground(backdrop(r));
        }
    }
    static void floatBar(Reader r,View view){
        raised(r,view,30);
        if(enabled())view.setElevation(r.dp(5));
    }
    static RippleDrawable ripple(Reader r,GradientDrawable background){
        return new RippleDrawable(ColorStateList.valueOf(0x28245843),background,null);
    }
}
