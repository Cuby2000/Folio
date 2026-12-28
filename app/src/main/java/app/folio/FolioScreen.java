package app.folio;

import android.app.Dialog;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.lang.ref.WeakReference;

/** Show feedback in the currently visible Folio window without retaining an activity. */
class FolioScreen extends Dialog {
    private static WeakReference<FrameLayout> host=new WeakReference<>(null);
    private static WeakReference<Reader> activity=new WeakReference<>(null);
    private final Reader owner;
    FolioScreen(Reader reader){
        super(reader,R.style.Folio);owner=reader;
        if(Themes.dark()){
            getWindow().setStatusBarColor(Reader.PAPER);
            getWindow().setNavigationBarColor(Reader.PAPER);
            getWindow().getDecorView().setSystemUiVisibility(0);
        }
        if(FolioMotion.enabled()&&getWindow()!=null)getWindow().setWindowAnimations(R.style.FolioScreenMotion);
    }
    @Override public void setContentView(View view){GlassUI.screen(owner,view);super.setContentView(view);}
    public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)focus(owner,getWindow());
    }
    static void focus(Reader r,Window w){
        View content=w.findViewById(android.R.id.content);
        if(content instanceof FrameLayout){
            host=new WeakReference<>((FrameLayout)content);
            activity=new WeakReference<>(r);
        }
    }
    static boolean banner(String text){
        FrameLayout frame=host.get();Reader r=activity.get();
        if(frame==null||r==null||r.isDestroyed()||!frame.hasWindowFocus()||!frame.isAttachedToWindow())return false;
        View old=frame.findViewWithTag("folio-banner");
        if(old!=null)frame.removeView(old);
        TextView label=r.label(text,15,Color.WHITE,true);label.setTag("folio-banner");
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        label.setGravity(Gravity.CENTER);r.pad(label,18,14);
        label.setBackground(r.round(Reader.INK,16));label.setElevation(r.dp(12));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        int bottom=0;
        if(android.os.Build.VERSION.SDK_INT>=30&&frame.getRootWindowInsets()!=null)
            bottom=frame.getRootWindowInsets().getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()).bottom;
        lp.setMargins(r.dp(16),0,r.dp(16),bottom+r.dp(22));
        label.setOnClickListener(v->frame.removeView(v));
        frame.addView(label,lp);FolioMotion.enter(label,0,r.dp(10));
        label.postDelayed(()->frame.removeView(label),text.length()>70?6000:3500);
        return true;
    }
}
