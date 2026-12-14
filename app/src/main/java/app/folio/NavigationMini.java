package app.folio;

import android.view.*;
import android.widget.*;
import static app.folio.Reader.*;

/** Keeps playback controls visible on main browsing screens while audio is active. */
final class NavigationMini extends LinearLayout {
    final Reader r;final TextView title,play;
    final Runnable tick=new Runnable(){public void run(){if(!isAttachedToWindow())return;refresh();postDelayed(this,750);}};
    NavigationMini(Reader r){super(r);this.r=r;setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);r.pad(this,8,4);setBackgroundColor(MINT);
        title=r.label("",15,INK,true);title.setMaxLines(2);r.flex(this,title);
        play=r.actionButton("Pause",()->{if(r.n!=null&&r.n.playing)r.n.pause();refresh();},false);addView(play);refresh();
    }
    void refresh(){boolean playing=r.n!=null&&r.n.playing;setVisibility(playing?VISIBLE:GONE);if(playing)title.setText(r.n.title);}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();removeCallbacks(tick);post(tick);}
    @Override protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();}
}
