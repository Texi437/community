package com.example.neighborhood.ui.activity;

import android.os.Bundle;
import com.example.neighborhood.R;
import com.example.neighborhood.model.CommunityActivity;
import com.example.neighborhood.ui.common.CardPager;
import com.example.neighborhood.ui.common.GlassTheme;
import com.example.neighborhood.ui.common.ScreenFragment;
import com.example.neighborhood.ui.common.Times;
import com.example.neighborhood.ui.common.Views;
import com.example.neighborhood.ui.interest.OpportunityFragment;
import java.util.ArrayList;
import java.util.List;

public final class ActivityListFragment extends ScreenFragment<List<CommunityActivity>> {

  public static ActivityListFragment create(String scope) {
    ActivityListFragment fragment = new ActivityListFragment();
    Bundle args = new Bundle();
    args.putString("scope", scope);
    fragment.setArguments(args);
    return fragment;
  }

  private String scope() {
    return requireArguments().getString("scope", "all");
  }

  @Override
  protected String title() {
    switch (scope()) {
      case "created":
        return "我发起的";
      case "enrolled":
        return "我的报名";
      case "review":
        return "活动例外";
      default:
        return "社区活动";
    }
  }

  @Override
  protected List<CommunityActivity> loadData() {
    return app.activities.list(session, scope());
  }

  @Override
  protected int backdrop() {
    return scope().equals("all") ? R.drawable.community_activity : 0;
  }

  @Override
  protected void render(List<CommunityActivity> activities) {
    String scope = scope();
    boolean carousel = scope.equals("all");
    if (carousel) {
      binding.toolbarTitle.setText(null);
      GlassTheme.sectionHeading(binding.body, title());
      GlassTheme.card(binding.body, null, "发现活动机会", null, () -> open(new OpportunityFragment()));
      button("＋ 发起活动", () -> open(new ActivityFormFragment()));
    } else {
      heading(title(), null);
    }
    if (activities.isEmpty()) {
      Views.card(binding.body, null, "这里暂时没有活动", null, null);
      return;
    }
    List<CardPager.Item> cards = new ArrayList<>();
    long now = System.currentTimeMillis();
    for (CommunityActivity activity : activities) {
      String status = activity.statusLabel(now);
      if (scope.equals("enrolled") && activity.enrollmentStatus != null) {
        switch (activity.enrollmentStatus) {
          case WITHDRAWN:
            status += " · 已退出";
            break;
          case CONFIRMED:
            status += " · 已报名";
            break;
          case CANCELLED:
            status += " · 报名已取消";
            break;
        }
      }
      String detail =
          Times.range(activity.time)
              + "\n" + activity.enrollmentCount + " / " + activity.capacity + " 人已报名";
      cards.add(
          new CardPager.Item(
              activity.topic + " · " + status,
              activity.title,
              detail,
              ActivityArtwork.cover(activity),
              () -> open(ActivityDetailFragment.create(activity.id))));
    }
    if (carousel) {
      // 活动卡片沿用接口返回顺序，翻页时切换已加载的活动。
      CardPager.show(binding.body, cards);
    } else {
      for (CardPager.Item card : cards) {
        Views.card(binding.body, card.tag(), card.title(), card.detail(), card.open())
            .setCardBackgroundColor(requireContext().getColor(R.color.warm));
      }
    }
  }
}
