package com.example.neighborhood.ui.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.animation.LinearInterpolator;
import androidx.appcompat.widget.AppCompatButton;
import com.example.neighborhood.R;
import com.example.neighborhood.ui.common.Views;

final class SosButton extends AppCompatButton {
  private static final long HOLD_MILLIS = 5_000;
  private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final ValueAnimator progress = ValueAnimator.ofFloat(0f, 1f);
  private boolean holding;
  private final Runnable finishHold = () -> {
    if (!holding || !isEnabled() || !isShown() || !hasWindowFocus()) return;
    cancelHold();
    performClick();
  };

  SosButton(Context context, Runnable chooseNumber) {
    super(context);
    GradientDrawable circle = new GradientDrawable();
    circle.setShape(GradientDrawable.OVAL);
    circle.setColor(0xFFB83035);
    setBackground(circle);
    setBackgroundTintList(null);
    setGravity(Gravity.CENTER);
    setPadding(0, 0, 0, 0);
    setAllCaps(false);
    setText(R.string.emergency_hold_to_choose);
    setTextColor(Color.WHITE);
    setTextSize(17);
    setTypeface(Typeface.DEFAULT_BOLD);
    setOnClickListener(v -> chooseNumber.run());
    ring.setColor(Color.WHITE);
    ring.setStyle(Paint.Style.STROKE);
    ring.setStrokeWidth(Views.dp(context, 3));
    progress.setDuration(HOLD_MILLIS);
    progress.setInterpolator(new LinearInterpolator());
    progress.addUpdateListener(a -> invalidate());
  }

  private void startHold() {
    cancelHold();
    holding = true;
    setPressed(true);
    progress.start();
    postDelayed(finishHold, HOLD_MILLIS);
  }

  void cancelHold() {
    holding = false;
    removeCallbacks(finishHold);
    progress.cancel();
    setPressed(false);
    invalidate();
  }

  @Override public boolean onTouchEvent(MotionEvent event) {
    if (!isEnabled()) return super.onTouchEvent(event);
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        getParent().requestDisallowInterceptTouchEvent(true);
        startHold();
        return true;
      case MotionEvent.ACTION_MOVE:
        if (event.getX() < 0 || event.getY() < 0 || event.getX() >= getWidth()
            || event.getY() >= getHeight()) cancelHold();
        return true;
      case MotionEvent.ACTION_POINTER_DOWN:
      case MotionEvent.ACTION_CANCEL:
      case MotionEvent.ACTION_UP:
        cancelHold();
        getParent().requestDisallowInterceptTouchEvent(false);
        return true;
      default: return true;
    }
  }

  private boolean activates(int code) {
    return code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER
        || code == KeyEvent.KEYCODE_SPACE;
  }
  @Override public boolean onKeyDown(int code, KeyEvent event) {
    if (!activates(code)) return super.onKeyDown(code, event);
    if (event.getRepeatCount() == 0) startHold();
    return true;
  }
  @Override public boolean onKeyUp(int code, KeyEvent event) {
    if (!activates(code)) return super.onKeyUp(code, event);
    cancelHold();
    return true;
  }
  @Override public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (!focused) cancelHold();
  }
  @Override protected void onDetachedFromWindow() {
    cancelHold();
    super.onDetachedFromWindow();
  }
  @Override protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (!holding) return;
    float inset = ring.getStrokeWidth() * 2;
    canvas.drawArc(inset, inset, getWidth() - inset, getHeight() - inset, -90,
        360 * progress.getAnimatedFraction(), false, ring);
  }
}
