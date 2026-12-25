package com.example.neighborhood.ui.activity;

import androidx.annotation.DrawableRes;
import com.example.neighborhood.R;

final class ActivityArtwork {
  private ActivityArtwork() {}

  static @DrawableRes int customCover(String title) {
    if ("邻里共读一小时".equals(title)) return R.drawable.community_readtogether;
    if ("社区读书分享".equals(title)) return R.drawable.community_read;
    if ("周末社区清洁日".equals(title)) return R.drawable.community_clean;
    return title.contains("跳蚤") ? R.drawable.activity_market : 0;
  }
}
