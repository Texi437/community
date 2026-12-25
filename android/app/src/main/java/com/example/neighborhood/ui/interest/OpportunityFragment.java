package com.example.neighborhood.ui.interest;

import android.os.Bundle;
import com.example.neighborhood.model.*;
import com.example.neighborhood.ui.activity.ActivityFormFragment;
import com.example.neighborhood.ui.common.*;
import com.example.neighborhood.model.OpportunityBoard.*;
import com.example.neighborhood.ui.activity.ActivityDetailFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class OpportunityFragment extends ScreenFragment<OpportunityFragment.Data> {
  private static final String PREVIEW_STRENGTHS = "previewStrengths";

  record Data(OpportunityBoard board, RecommendationPreview preview, List<Venue> venues,
              List<CommunityActivity> events) {}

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
    return previewStrengths() == null ? "发现活动机会" : "活动推荐预览";
  }

  @Override
  protected Data loadData() {
    Bundle ratings = previewStrengths();
    if (ratings == null) {
      return new Data(app.venues.board(session), null, List.of(), app.activities.list(session, "all"));
    }
    Map<String, Integer> strengths = new LinkedHashMap<>();
    for (String key : ratings.keySet()) strengths.put(key, ratings.getInt(key));
    return new Data(null, app.interests.previewRecommendations(session, strengths),
        app.activities.venues(), List.of());
  }

  private Bundle previewStrengths() {
    return getArguments() == null ? null : getArguments().getBundle(PREVIEW_STRENGTHS);
  }

  @Override
  protected void render(Data data) {
    if (data.preview() != null) {
      showPreview(data);
      return;
    }
    heading("和邻居一起做喜欢的事", null);
    Views.card(binding.body, "", "更新兴趣与时间", null, () -> open(new InterestFragment()));
    for (var notice : data.board().notices()) {
      Views.card(binding.body, "活动提醒", notice.title(), Times.format(notice.start()) + "\n" + notice.message(),
          () -> showNotice(notice, data.board().options()));
    }
    // 合并同一场地的同主题时段，卡片顺序沿用后端推荐结果。
    Map<String, List<Option>> groups = new LinkedHashMap<>();
    for (Option option : data.board().options()) {
      groups.computeIfAbsent(option.topic() + ":" + option.venueId(), key -> new ArrayList<>()).add(option);
    }
    for (CommunityActivity event : data.events()) {
      if (groups.values().stream().noneMatch(g -> g.get(0).topic().equals(event.topicCode))) continue;
      Views.card(binding.body, "开放报名", event.title, when(event.time.start, event.time.end) + "\n" + event.venueName,
          () -> open(ActivityDetailFragment.create(event.id)));
    }
    for (List<Option> slots : groups.values()) {
      Option first = slots.stream().filter(Option::chosen).findFirst().orElse(slots.get(0));
      String more = slots.size() == 1 ? "" : " · " + slots.size() + " 个时段";
      Views.card(binding.body, first.audience(), first.title(), when(first.start(), first.end()) + more
          + "\n" + first.venue() + " · " + summary(first), () -> pick(slots));
    }
    if (groups.isEmpty()) Views.card(binding.body, "", "暂无合适时段", "可调整兴趣或空闲时间", null);
    button("自主发起活动", () -> open(new ActivityFormFragment()));
  }

  private static String when(long start, long end) {
    return Times.format(start).substring(5) + "–" + Times.format(end).substring(11);
  }

  private static String summary(Option item) {
    if ("OPEN".equals(item.mode())) return item.chosen() ? "已标记 · 自由前往" : "自由前往";
    if ("FORMAL".equals(item.mode())) return "可发起报名";
    if ("CONFIRMED".equals(item.response())) return "已确认参加";
    if (item.ready()) return item.chosen() ? "已成团 · 待确认" : "已成团";
    String count = item.interested() < 0 ? "" : item.interested() + " 人有意愿 · ";
    return (item.chosen() ? "已响应 · " : "") + count + item.threshold() + " 人成团";
  }

  private void pick(List<Option> slots) {
    if (slots.size() == 1) {
      details(slots.get(0));
      return;
    }
    String[] labels = slots.stream().map(o -> when(o.start(), o.end()) + "  " + summary(o)).toArray(String[]::new);
    new MaterialAlertDialogBuilder(requireContext()).setTitle("选择时段")
        .setItems(labels, (dialog, index) -> details(slots.get(index)))
        .setNegativeButton("取消", null).show();
  }

  private void details(Option item) {
    String info = item.venue() + " · " + when(item.start(), item.end()) + "\n";
    if ("GROUP".equals(item.mode())) {
      if (item.interested() >= 0) info += "已有 " + item.interested() + " 人有意愿。";
      info += item.threshold() + " 人成团，上限 " + item.capacity() + " 人。人数不足时释放场地。";
    } else if ("OPEN".equals(item.mode())) {
      info += "自由前往，表达意愿不占座。";
    } else {
      info += "发起后按社区活动流程报名。";
    }
    var dialog = new MaterialAlertDialogBuilder(requireContext()).setTitle(item.title())
        .setMessage(info + "\n" + item.rules()).setNegativeButton("关闭", null);
    if ("FORMAL".equals(item.mode())) {
      dialog.setPositiveButton("发起活动", (d, w) -> open(ActivityFormFragment.fromOpportunity(item.draft())));
    } else if (session.role == Session.Role.RESIDENT) {
      if (!item.chosen()) {
        dialog.setPositiveButton("我也想参加", (d, w) -> respond(item, "INTERESTED", "已记录意愿"));
      } else {
        if (item.ready() && !"CONFIRMED".equals(item.response())) {
          dialog.setPositiveButton("确认参加", (d, w) -> respond(item, "CONFIRMED", "已确认参加"));
        }
        dialog.setNeutralButton("取消意愿", (d, w) -> respond(item, "WITHDRAWN", "已取消意愿"));
      }
    }
    dialog.show();
  }

  private void respond(Option item, String action, String message) {
    submit(() -> app.venues.respond(session, item.id(), action), message);
  }

  private void showNotice(Notice notice, List<Option> options) {
    var item = options.stream().filter(o -> o.id().equals(notice.opportunity())).findFirst();
    if (item.isPresent() && item.get().ready()) {
      details(item.get());
      return;
    }
    new MaterialAlertDialogBuilder(requireContext()).setTitle(notice.title())
        .setMessage(notice.message()).setPositiveButton("知道了",
            (d, w) -> submit(() -> app.venues.read(session, notice.id()), "已读")).show();
  }

  private void showPreview(Data data) {
    heading(data.preview().mode() == RecommendationPreview.Mode.FCM ? "FCM 推荐排序" : "规则推荐排序", null);
    var seen = new HashSet<String>();
    for (Opportunity item : data.preview().recommendations()) {
      if (!seen.add(item.topicCode + ":" + item.venueId)) continue;
      String venue = data.venues().stream().filter(v -> v.id.equals(item.venueId)).map(v -> v.name)
          .findFirst().orElse("");
      Views.card(binding.body, item.topic, item.title, when(item.time.start, item.time.end) + " · " + venue,
          () -> open(new OpportunityFragment()));
    }
    if (seen.isEmpty()) Views.card(binding.body, "", "暂无合适时段", null, null);
  }
}
