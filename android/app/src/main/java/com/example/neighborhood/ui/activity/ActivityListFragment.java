package com.example.neighborhood.ui.activity;

import android.os.Bundle;
import com.example.neighborhood.R;
import com.example.neighborhood.model.*;
import com.example.neighborhood.ui.common.*;
import com.example.neighborhood.ui.home.HomeNavigation;
import com.example.neighborhood.ui.interest.OpportunityFragment;
import java.util.*;

public final class ActivityListFragment extends ScreenFragment<List<ActivityListFragment.Row>> {
  private HomeNavigation navigation;
  private int unread;

  @Override
  public void onStart() {
    super.onStart();
    if (!host().canGoBack() && session != null) {
      navigation = HomeNavigation.attach(requireActivity(), backgroundResource());
      binding.getRoot().setBackgroundColor(android.graphics.Color.TRANSPARENT);
    }
  }

  @Override
  public void onStop() {
    if (navigation != null) navigation.restore();
    navigation = null;
    super.onStop();
  }

  record Row(CommunityActivity activity, int count, Enrollment.Status enrollment) {}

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
  protected List<Row> loadData() {
    if (scope().equals("all")) unread = app.venues.unread(session);
    List<Row> result = new ArrayList<>();
    for (CommunityActivity activity : app.activities.list(session, scope())) {
      result.add(new Row(activity, activity.enrollmentCount, activity.enrollmentStatus));
    }
    return result;
  }

  @Override
  protected void render(List<Row> activities) {
    if (scope().equals("all")) {
      ((android.view.View)binding.toolbarTitle.getParent()).setVisibility(android.view.View.GONE);
      GlassTheme.art(binding.body,"社区活动");
      button(unread > 0 ? "发现活动机会 · " + unread + " 条提醒" : "发现活动机会",
          () -> open(new OpportunityFragment()));
      button("＋ 发起活动",()->open(new ActivityFormFragment()));
      ActivityDeck.show(binding.body,activities,row->open(ActivityDetailFragment.create(row.activity().id)));
      return;
    }
    heading(title(), null);
    if (activities.isEmpty()) Views.card(binding.body, "", "这里暂时没有活动", null, null);
    for (Row row : activities) {
      CommunityActivity activity = row.activity();
      String status = activity.statusLabel(System.currentTimeMillis());
      if (scope().equals("enrolled") && row.enrollment() != null) {
        switch (row.enrollment()) {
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
          Times.range(activity.time) + "\n" + row.count() + " / " + activity.capacity + " 人已报名";
      com.google.android.material.card.MaterialCardView card =
          Views.card(
              binding.body,
              activity.topic + " · " + status,
              activity.title,
              detail,
              () -> open(ActivityDetailFragment.create(activity.id)));
      card.setCardBackgroundColor(requireContext().getColor(R.color.warm));
    }
  }
}
