package com.example.neighborhood.ui.common;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import androidx.core.widget.NestedScrollView;
/** The whole page accepts wheel scrolling, including over cards and form controls. */
public final class PageScrollView extends NestedScrollView {
  public PageScrollView(Context c, AttributeSet attrs) { super(c,attrs); }
  @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
    if(event.getAction()==MotionEvent.ACTION_SCROLL && (event.getMetaState() & android.view.KeyEvent.META_SHIFT_ON)==0) {
      float amount=event.getAxisValue(MotionEvent.AXIS_VSCROLL);
      if(amount!=0 && canScrollVertically(amount>0?-1:1)) {
        smoothScrollBy(0,Math.round(-amount*Views.dp(getContext(),64)));
        return true;
      }
    }
    return super.dispatchGenericMotionEvent(event);
  }
}
