package com.example.neighborhood.ui.interest;

import android.os.Bundle;
import com.example.neighborhood.model.*;
import com.example.neighborhood.ui.activity.ActivityFormFragment;
import com.example.neighborhood.ui.common.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class OpportunityFragment extends ScreenFragment<OpportunityFragment.Data> {
  private static final String PREVIEW_STRENGTHS = "previewStrengths";

  record Data(List<Opportunity> opportunities, List<Venue> venues, RecommendationPreview.Mode mode) {}

  static OpportunityFragment preview(Map<String, Integer> strengths) {
    Bundle ratings = new Bundle();
    for (Map.Entry<String, Integer> entry : strengths.entrySet())
      ratings.putInt(entry.getKey(), entry.getValue());
    Bundle args = new Bundle();
    args.putBundle(PREVIEW_STRENGTHS, ratings);
    OpportunityFragment fragment = new OpportunityFragment();
    fragment.setArguments(args);
    return fragment;
  }

  @Override
  protected String title() {
    return previewStrengths() == null ? "发现共同兴趣" : "活动推荐预览";
  }

  @Override
  protected Data loadData() {
    Bundle ratings = previewStrengths();
    if (ratings == null)
      return new Data(app.interests.opportunities(session), app.activities.venues(), null);

    Map<String, Integer> strengths = new LinkedHashMap<>();
    for (String topic : ratings.keySet()) strengths.put(topic, ratings.getInt(topic));
    RecommendationPreview preview = app.interests.previewRecommendations(session, strengths);
    return new Data(preview.recommendations(), app.activities.venues(), preview.mode());
  }

  private Bundle previewStrengths() {
    Bundle args = getArguments();
    return args == null ? null : args.getBundle(PREVIEW_STRENGTHS);
  }

  @Override
  protected void render(Data data) {
    List<Opportunity> opportunities = data.opportunities();
    if (data.mode() == null) {
      heading("和邻居一起做喜欢的事", null);
      Views.card(binding.body, "", "更新兴趣与时间", null, () -> open(new InterestFragment()));
    } else {
      heading(data.mode() == RecommendationPreview.Mode.FCM ? "FCM 推荐排序" : "规则推荐排序", null);
    }
    if (opportunities.isEmpty())
      Views.card(
          binding.body, "", "暂时没有合适的建议", "你也可以自主发起活动", () -> open(new ActivityFormFragment()));
    for (Opportunity opportunity : opportunities) {
      String counts =
          opportunity.showExactCount
              ? "潜在需求 "
                  + opportunity.potentialCount
                  + " 人 · 近期有意愿 "
                  + opportunity.willingCount
                  + " 人\n完整时段可参与 "
                  + opportunity.availableCount
                  + " 人"
              : "有邻居对这个主题感兴趣";
      String venue =
          data.venues().stream()
              .filter(v -> v.id.equals(opportunity.venueId))
              .map(v -> v.name)
              .findFirst()
              .orElse("");
      Views.card(
          binding.body,
          opportunity.topic,
          opportunity.title,
          opportunity.reason
              + "\n"
              + Times.range(opportunity.time)
              + "\n"
              + venue
              + "\n"
              + counts
              + "\n更新于 "
              + Times.format(opportunity.updatedAt),
          () -> open(ActivityFormFragment.fromOpportunity(opportunity)));
    }
    button("自主发起活动", () -> open(new ActivityFormFragment()));
  }
}
