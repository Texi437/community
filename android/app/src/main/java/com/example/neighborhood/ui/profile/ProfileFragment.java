package com.example.neighborhood.ui.profile;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.example.neighborhood.R;
import java.util.Map;
import java.util.stream.Collectors;
import com.example.neighborhood.model.*;
import com.example.neighborhood.ui.activity.ActivityListFragment;
import com.example.neighborhood.ui.common.*;
import com.example.neighborhood.ui.home.HomeNavigation;
import com.example.neighborhood.ui.interest.InterestFragment;
import com.example.neighborhood.ui.workspace.WorkspaceFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class ProfileFragment extends ScreenFragment<ProfileFragment.Data> {
  record Data(ResidentProfile profile, String interestSummary) {}

  private HomeNavigation navigation;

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

  @Override
  protected String title() {
    return "我的";
  }

  @Override
  protected Data loadData() {
    ResidentProfile profile = app.accounts.profile(session, session.userId);
    return new Data(profile, session.role == Session.Role.RESIDENT ? interestSummary() : null);
  }

  @Override
  protected void render(Data data) {
    ResidentProfile profile = data.profile();
    ((View) binding.toolbarTitle.getParent()).setVisibility(View.GONE);
    showHeader(profile.userId);
    GlassTheme.art(binding.body, "关于我");
    Views.card(binding.body, "昵称", profile.nickname, "编辑  ›",
        () -> open(ProfileEditFragment.create(profile.userId)));
    if (session.role == Session.Role.RESIDENT) {
      GlassTheme.art(binding.body,"兴趣");
      Views.card(binding.body, "", "♫  " + data.interestSummary(), "编辑兴趣与近期安排  ›",
          () -> open(new InterestFragment()));
    }
    Views.card(binding.body, "", "我的报名", null, () -> open(ActivityListFragment.create("enrolled")));
    Views.card(
        binding.body, "", "我发起的活动", null, () -> open(ActivityListFragment.create("created")));
    Views.card(binding.body, "", "本地草稿", null, () -> open(new DraftsFragment()));
    if (session.role != Session.Role.RESIDENT)
      Views.card(binding.body, "", "工作台", null, () -> open(new WorkspaceFragment()));
    button(
        "退出登录",
        () ->
            new MaterialAlertDialogBuilder(requireContext())
                .setTitle("退出当前账号？")
                .setNegativeButton("继续使用", null)
                .setPositiveButton(
                    "退出",
                    (dialog, which) ->
                        model.execute(
                            () -> {
                              try {
                                app.accounts.logout(session);
                              } finally {
                                app.signOut();
                              }
                              return null;
                            },
                            "已退出登录"))
                .show());
  }

  private void showHeader(String userId) {
    var context = requireContext();
    FrameLayout header = new FrameLayout(context);
    binding.body.addView(header, new LinearLayout.LayoutParams(-1, Views.dp(context, 236)));

    ImageView cover = new ImageView(context);
    cover.setImageResource(R.drawable.profile_cover);
    cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
    cover.setContentDescription("个人主页封面");
    cover.setBackground(GlassTheme.surface(context, 20));
    cover.setClipToOutline(true);
    header.addView(cover, new FrameLayout.LayoutParams(-1, Views.dp(context, 198)));

    ImageView avatar = new ImageView(context);
    avatar.setImageResource(R.drawable.ic_user);
    avatar.setImageTintList(ColorStateList.valueOf(Color.WHITE));
    avatar.setPadding(20, 20, 20, 20);
    avatar.setBackground(GlassTheme.surface(context, 60));
    avatar.setContentDescription("编辑我的资料");
    int size = Views.dp(context, 84);
    header.addView(avatar, new FrameLayout.LayoutParams(size, size, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
    avatar.setOnClickListener(v -> open(ProfileEditFragment.create(userId)));
  }

  private String interestSummary() {
    try {
      Map<String, Integer> ratings = app.interests.strengths(session);
      String topics =
          app.interests.topics(session).stream()
              .filter(topic -> ratings.getOrDefault(topic.code, 0) > 0)
              .map(topic -> topic.label)
              .collect(Collectors.joining("、"));
      return topics.isEmpty() ? "点击设置兴趣" : topics;
    } catch (IllegalStateException error) {
      return "暂无法加载兴趣，点此查看或编辑";
    }
  }
}
