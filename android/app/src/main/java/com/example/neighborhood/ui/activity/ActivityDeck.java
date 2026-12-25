package com.example.neighborhood.ui.activity;

import android.view.*;
import android.widget.*;
import androidx.viewpager.widget.*;
import com.example.neighborhood.R;
import com.example.neighborhood.ui.common.*;
import java.util.*;
import java.util.function.Consumer;

final class ActivityDeck {
  static void show(LinearLayout body, List<ActivityListFragment.Row> rows,
                   Consumer<ActivityListFragment.Row> open) {
    if (rows.isEmpty()) {
      Views.card(body, "", "这里暂时没有活动", null, null);
      return;
    }
    List<ActivityListFragment.Row> sorted = new ArrayList<>(rows);
    sorted.sort(Comparator.comparingInt(row -> row.activity().title.contains("跳蚤") ? 0 : 1));
    CardPager pager = CardPager.addTo(body, 440, .2f);
    pager.setAdapter(new PagerAdapter() {
      @Override public int getCount() { return sorted.size(); }
      @Override public boolean isViewFromObject(View view, Object item) { return view == item; }

      @Override public Object instantiateItem(ViewGroup parent, int position) {
        var row = sorted.get(position);
        var activity = row.activity();
        var context = body.getContext();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = Views.dp(context, 16);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(GlassTheme.surface(context, 24));

        ImageView image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int cover = ActivityArtwork.customCover(activity.title);
        image.setImageResource(cover != 0 ? cover : R.drawable.community_morning_run);
        image.setContentDescription(activity.title);
        image.setBackground(GlassTheme.surface(context, 18));
        image.setClipToOutline(true);
        card.addView(image, new LinearLayout.LayoutParams(-1, 0, 1));
        Views.text(card, activity.title, 24, R.color.ink).setPadding(0, pad, 0, 0);
        Views.text(card, Times.range(activity.time), 12, R.color.muted);
        GlassTheme.apply(card);
        card.setOnClickListener(v -> open.accept(row));
        parent.addView(card);
        return card;
      }

      @Override public void destroyItem(ViewGroup parent, int position, Object item) {
        parent.removeView((View) item);
      }
    });
  }
}
