package com.example.neighborhood.ui.profile;

import com.example.neighborhood.R;
import com.example.neighborhood.databinding.ViewProfileHeaderBinding;
import com.example.neighborhood.model.ResidentProfile;
import com.example.neighborhood.model.Session;
import com.example.neighborhood.ui.activity.ActivityListFragment;
import com.example.neighborhood.ui.common.GlassTheme;
import com.example.neighborhood.ui.common.ScreenFragment;
import com.example.neighborhood.ui.interest.InterestFragment;
import com.example.neighborhood.ui.workspace.WorkspaceFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Map;
import java.util.stream.Collectors;

public final class ProfileFragment extends ScreenFragment<ProfileFragment.Data> {
  record Data(ResidentProfile profile, String interestSummary) {}

  @Override
  protected String title() {
    return "我的";
  }

  @Override
  protected int backdrop() {
    return R.drawable.community_me;
  }

  @Override
  protected Data loadData() {
    ResidentProfile profile = app.accounts.profile(session, session.userId);
    return new Data(profile, session.role == Session.Role.RESIDENT ? interestSummary() : null);
  }

  @Override
  protected void render(Data data) {
    ResidentProfile profile = data.profile();
    binding.toolbarTitle.setText(null);
    GlassTheme.sectionHeading(binding.body, getString(R.string.profile_about));
    ViewProfileHeaderBinding header =
        ViewProfileHeaderBinding.inflate(getLayoutInflater(), binding.body, true);
    header.nickname.setText(profile.nickname);
    header.editAvatar.setOnClickListener(view -> open(ProfileEditFragment.create(profile.userId)));
    if (session.role == Session.Role.RESIDENT)
      GlassTheme.card(
          binding.body, null, "兴趣与近期安排", data.interestSummary(),
          () -> open(new InterestFragment()));
    GlassTheme.card(binding.body, null, "我的报名", null, () -> open(ActivityListFragment.create("enrolled")));
    GlassTheme.card(
        binding.body, "", "我发起的活动", null, () -> open(ActivityListFragment.create("created")));
    GlassTheme.card(binding.body, null, "本地草稿", null, () -> open(new DraftsFragment()));
    if (session.role != Session.Role.RESIDENT)
      GlassTheme.card(binding.body, null, "工作台", null, () -> open(new WorkspaceFragment()));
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

  private String interestSummary() {
    try {
      Map<String, Integer> ratings = app.interests.strengths(session);
      String topics =
          app.interests.topics(session).stream()
              .filter(topic -> ratings.getOrDefault(topic.code, 0) > 0)
              .map(topic -> topic.label)
              .collect(Collectors.joining("、"));
      return topics.isEmpty() ? "设置兴趣和可参加的时间" : topics;
    } catch (IllegalStateException error) {
      return "暂无法加载兴趣，点此查看或编辑";
    }
  }
}
