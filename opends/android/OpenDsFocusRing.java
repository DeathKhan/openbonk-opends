// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.animation.ValueAnimator;
import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/** An independent render node lets the focus corners breathe without repainting the panel. */
final class OpenDsFocusRing extends View {
    private final Rect button=new Rect(), clip=new Rect();
    private final ValueAnimator breath;
    private OpenDsSkin.Face face;
    private boolean menu, systemMotion=true;
    private float travel;
    private final Runnable recheckMotion=this::syncMotion;
    private final ContentObserver motionPreference=new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) {
            readMotionPreference();
            // WindowManager may deliver the process-wide animator scale one
            // frame after notifying this settings observer.
            removeCallbacks(recheckMotion);postDelayed(recheckMotion,100);
        }
    };

    OpenDsFocusRing(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
        breath=ValueAnimator.ofFloat(0f,1f);
        breath.setDuration(900);
        breath.setRepeatCount(ValueAnimator.INFINITE);
        breath.setRepeatMode(ValueAnimator.REVERSE);
        breath.setInterpolator(new AccelerateDecelerateInterpolator());
        breath.addUpdateListener(a->setTravel(a.getAnimatedFraction()));
    }

    private void setTravel(float fraction) {
        if(travel==fraction)return;
        travel=fraction;
        setAlpha(1f-.30f*fraction);
        invalidate();
    }

    void follow(OpenDsSkin.Face next,Rect bounds,Rect visible,boolean inMenu) {
        if(face!=next || !button.equals(bounds) || !clip.equals(visible)) {
            face=next;button.set(bounds);clip.set(visible);
            setClipBounds(clip);invalidate();
        }
        menu=inMenu;
        syncMotion();
    }
    void clear() {
        if(face==null)return;
        face=null;menu=false;syncMotion();invalidate();
    }
    private void syncMotion() {
        if(breath==null)return;
        if(menu && systemMotion && isAttachedToWindow() && isShown() && getWindowVisibility()==VISIBLE && ValueAnimator.areAnimatorsEnabled()) {
            if(!breath.isStarted())breath.start();
        } else {
            if(breath.isStarted())breath.cancel();
            setTravel(0f);
        }
    }
    private void readMotionPreference() {
        systemMotion=Settings.Global.getFloat(getContext().getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0;
        syncMotion();
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getContext().getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,motionPreference);
        readMotionPreference();
    }
    @Override protected void onDetachedFromWindow() {
        getContext().getContentResolver().unregisterContentObserver(motionPreference);
        removeCallbacks(recheckMotion);
        clear();super.onDetachedFromWindow();
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);syncMotion();
    }
    @Override public boolean hasOverlappingRendering() { return false; }
    @Override protected void onDraw(Canvas canvas) { if(face!=null)face.drawFocusOutside(canvas,button,travel); }
}
