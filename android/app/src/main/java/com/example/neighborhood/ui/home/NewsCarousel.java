package com.example.neighborhood.ui.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import androidx.lifecycle.SavedStateHandle;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;
import com.example.neighborhood.R;
import com.example.neighborhood.ui.common.CardPager;
import com.example.neighborhood.ui.common.Views;
import java.util.concurrent.CompletableFuture;

final class NewsCarousel extends FrameLayout {
  private record Slide(int image, String description) {}
  private static final Slide[] PHOTOS = {
    new Slide(R.drawable.news_chess, "居民在社区活动室下象棋"),
    new Slide(R.drawable.news_volunteers, "志愿者为环卫工人送上物资"),
    new Slide(R.drawable.news_dance, "大人和孩子一起练习舞蹈"),
    new Slide(R.drawable.news_planting, "孩子们学习种植绿植")
  };

  private final CardPager pager;
  private final ImageButton playback;
  private boolean paused;
  private boolean visible;
  private final Runnable advance = this::next;

  public NewsCarousel(Context context) {
    super(context);
    pager = new CardPager(context);
    pager.setAdapter(new Photos());
    addView(pager, -1, -1);

    playback = new ImageButton(context);
    playback.setImageTintList(ColorStateList.valueOf(Color.WHITE));
    GradientDrawable circle = new GradientDrawable();
    circle.setShape(GradientDrawable.OVAL);
    circle.setColor(0xA6122825);
    playback.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), circle, null));
    int size = Views.dp(context, 48);
    LayoutParams params = new LayoutParams(size, size, Gravity.TOP | Gravity.END);
    params.topMargin = Views.dp(context, 8);
    params.setMarginEnd(params.topMargin);
    addView(playback, params);
  }

  void bind(SavedStateHandle state) {
    Integer position = state.get("news_position");
    pager.setCurrentItem(position == null ? 0 : position, false);
    pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
      @Override public void onPageSelected(int position) {
        state.set("news_position", position);
        schedule();
      }
    });
    AccessibilityManager access = getContext().getSystemService(AccessibilityManager.class);
    paused = Boolean.TRUE.equals(state.get("news_paused")) || access.isTouchExplorationEnabled()
        || !ValueAnimator.areAnimatorsEnabled();
    updateButton();
    playback.setOnClickListener(view -> {
      paused = !paused;
      state.set("news_paused", paused);
      updateButton();
      schedule();
    });
  }

  private void updateButton() {
    playback.setImageResource(paused ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause);
    playback.setContentDescription(paused ? "播放社区新闻图片" : "暂停社区新闻轮播");
  }

  @Override protected void onMeasure(int widthSpec, int heightSpec) {
    // 沿用原新闻图片的宽高比，翻页时下方标题保持原位。
    int height = MeasureSpec.getSize(widthSpec) * 721 / 1080;
    super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
  }

  @Override public void onVisibilityAggregated(boolean isVisible) {
    super.onVisibilityAggregated(isVisible);
    visible = isVisible;
    schedule();
  }

  @Override public boolean dispatchTouchEvent(MotionEvent event) {
    int action = event.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) removeCallbacks(advance);
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) schedule();
    return super.dispatchTouchEvent(event);
  }

  private void schedule() {
    removeCallbacks(advance);
    if (visible && !paused) postDelayed(advance, 5000);
  }

  private void next() {
    int index = (pager.getCurrentItem() + 1) % PHOTOS.length;
    pager.setCurrentItem(index, index != 0 && ValueAnimator.areAnimatorsEnabled());
  }

  private final class Photos extends PagerAdapter {
    @Override public int getCount() { return PHOTOS.length; }
    @Override public boolean isViewFromObject(View view, Object item) { return view == item; }

    @Override public Object instantiateItem(ViewGroup parent, int position) {
      Slide slide = PHOTOS[position];
      ImageView photo = new ImageView(getContext());
      photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
      photo.setContentDescription("第 " + (position + 1) + " 张，共 " + PHOTOS.length + " 张，" + slide.description());
      photo.setOnClickListener(view -> next());
      parent.addView(photo);
      int width = Math.max(1, parent.getMeasuredWidth());
      CompletableFuture.supplyAsync(() -> decode(slide.image(), width))
          .thenAccept(bitmap -> post(() -> {
            if (photo.getParent() == parent) photo.setImageBitmap(bitmap);
          }));
      return photo;
    }

    @Override public void destroyItem(ViewGroup parent, int position, Object item) {
      parent.removeView((View) item);
    }
  }

  private Bitmap decode(int resource, int width) {
    BitmapFactory.Options options = new BitmapFactory.Options();
    options.inJustDecodeBounds = true;
    BitmapFactory.decodeResource(getResources(), resource, options);
    options.inJustDecodeBounds = false;
    options.inSampleSize = 1;
    while (options.outWidth / (options.inSampleSize * 2) >= width) options.inSampleSize *= 2;
    return BitmapFactory.decodeResource(getResources(), resource, options);
  }
}
