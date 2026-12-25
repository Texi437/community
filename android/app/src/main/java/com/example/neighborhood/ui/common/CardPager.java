package com.example.neighborhood.ui.common;
import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.viewpager.widget.ViewPager;

public final class CardPager extends ViewPager {
  private float downX, downY;
  private final int slop;

  public CardPager(Context context) {
    super(context);
    slop = ViewConfiguration.get(context).getScaledTouchSlop();
  }

  public static CardPager addTo(LinearLayout parent, int heightDp, float fade) {
    Context context = parent.getContext();
    CardPager pager = new CardPager(context);
    pager.setId(View.generateViewId());
    pager.setClipToPadding(false);
    pager.setPadding(0, 0, Views.dp(context, 26), 0);
    pager.setPageMargin(Views.dp(context, 12));
    pager.setOffscreenPageLimit(2);
    pager.setPageTransformer(false, (view, position) -> {
      float distance = Math.min(1, Math.abs(position));
      view.setScaleY(1 - distance * .07f);
      view.setAlpha(1 - distance * fade);
    });
    parent.addView(pager, -1, Views.dp(context, heightDp));
    controls(parent, pager);
    return pager;
  }

  @Override
  public boolean dispatchTouchEvent(MotionEvent event) {
    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
      downX = event.getX();
      downY = event.getY();
    } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
      float dx = Math.abs(event.getX() - downX);
      float dy = Math.abs(event.getY() - downY);
      // 滑动方向明确后，纵向手势交给外层页面。
      if (Math.max(dx, dy) > slop) getParent().requestDisallowInterceptTouchEvent(dx > dy);
    }
    return super.dispatchTouchEvent(event);
  }

  @Override
  public boolean onGenericMotionEvent(MotionEvent event) {
    if (event.getAction() == MotionEvent.ACTION_SCROLL) {
      float amount = event.getAxisValue(MotionEvent.AXIS_HSCROLL);
      if (amount == 0 && (event.getMetaState() & KeyEvent.META_SHIFT_ON) != 0)
        amount = -event.getAxisValue(MotionEvent.AXIS_VSCROLL);
      if (amount != 0 && getAdapter() != null) {
        int target = getCurrentItem() + (amount > 0 ? 1 : -1);
        setCurrentItem(Math.max(0, Math.min(getAdapter().getCount() - 1, target)), true);
        return true;
      }
    }
    return super.onGenericMotionEvent(event);
  }

  public static void controls(LinearLayout parent, ViewPager pager) {
    LinearLayout row = new LinearLayout(parent.getContext());
    row.setGravity(Gravity.CENTER_VERTICAL);
    parent.addView(row, new LinearLayout.LayoutParams(-1, Views.dp(parent.getContext(), 56)));
    TextView prev = control(row, "‹ 上一张");
    TextView count = control(row, "");
    TextView next = control(row, "下一张 ›");
    prev.setContentDescription("查看上一张卡片");
    next.setContentDescription("查看下一张卡片");
    prev.setOnClickListener(v -> pager.setCurrentItem(Math.max(0, pager.getCurrentItem() - 1), true));
    next.setOnClickListener(v -> {
      if (pager.getAdapter() != null)
        pager.setCurrentItem(Math.min(pager.getAdapter().getCount() - 1, pager.getCurrentItem() + 1), true);
    });

    // 工单筛选会替换整个适配器，未翻页时也要同步总数。
    Runnable update = () -> {
      int total = pager.getAdapter() == null ? 0 : pager.getAdapter().getCount();
      int current = pager.getCurrentItem();
      count.setText(total == 0 ? "0 / 0" : (current + 1) + " / " + total);
      prev.setAlpha(current > 0 ? 1f : .35f);
      next.setAlpha(current + 1 < total ? 1f : .35f);
    };
    pager.addOnPageChangeListener(new SimpleOnPageChangeListener() {
      @Override public void onPageSelected(int position) {
        update.run();
      }
    });
    pager.addOnAdapterChangeListener((view, oldAdapter, newAdapter) -> update.run());
    update.run();
  }

  private static TextView control(LinearLayout row, String label) {
    TextView text = new TextView(row.getContext());
    text.setText(label);
    text.setTextColor(0xFFFFFFFF);
    text.setTextSize(13);
    text.setGravity(Gravity.CENTER);
    row.addView(text, new LinearLayout.LayoutParams(0, -1, 1));
    return text;
  }
}
