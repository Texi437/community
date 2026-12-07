package com.example.neighborhood.ui.activity;

import androidx.annotation.DrawableRes;
import com.example.neighborhood.R;
import com.example.neighborhood.model.CommunityActivity;

final class ActivityArtwork {
  private ActivityArtwork() {}

  static @DrawableRes int cover(CommunityActivity activity) {
    String title = activity.title;
    if (title.contains("跳蚤") || title.contains("市集")) return R.drawable.activity_market;
    if ("FITNESS".equals(activity.topicCode) || title.contains("晨跑") || title.contains("跑步"))
      return R.drawable.community_morning_run;
    return R.drawable.community_activity;
  }
}
