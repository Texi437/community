package com.example.neighborhood.ui.workspace;

import android.os.Bundle;
import com.example.neighborhood.model.OpportunityBoard.Use;
import com.example.neighborhood.ui.common.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;

public final class VenueLedgerFragment extends ScreenFragment<List<Use>> {
  public static VenueLedgerFragment forOrder(String id) {
    VenueLedgerFragment page = new VenueLedgerFragment();
    Bundle args = new Bundle();
    args.putString("order", id);
    page.setArguments(args);
    return page;
  }

  private String orderId() {
    return getArguments() == null ? null : getArguments().getString("order");
  }

  @Override protected String title() {
    return orderId() == null ? "场地使用记录" : "关联活动";
  }

  @Override protected List<Use> loadData() {
    return app.venues.uses(session, orderId());
  }

  @Override protected void render(List<Use> uses) {
    if (orderId() != null) heading("核对时间和场地", "优先显示与工单地点、提交时间相近的记录");
    if (uses.isEmpty()) Views.card(binding.body, "", "暂无场地记录", null, null);
    for (Use use : uses) {
      Views.card(binding.body, use.linked() ? "本单已关联" : use.status(), use.title(),
          use.venue() + " · " + Times.format(use.start()) + "–" + Times.format(use.end()).substring(11)
              + "\n负责人：" + use.handler() + " · 关联工单 " + use.reports() + " 件", () -> detail(use));
    }
  }

  private void detail(Use use) {
    String counts = use.interested() < 0 ? "" : "意愿 " + use.interested() + " 人 · ";
    var dialog = new MaterialAlertDialogBuilder(requireContext()).setTitle(use.title())
        .setMessage(use.venue() + " · " + use.status() + "\n" + Times.format(use.start())
            + "–" + Times.format(use.end()).substring(11) + "\n" + counts + "确认 " + use.confirmed()
            + " 人 · 上限 " + use.capacity() + " 人\n" + use.rules())
        .setNegativeButton("关闭", null);
    String order = orderId();
    if (order == null && use.reports() > 0) {
      dialog.setPositiveButton("查看关联工单", (d, w) -> open(VenueReportsFragment.create(use)));
    }
    if (order != null) {
      String action = use.linked() ? "解除关联" : "关联到本工单";
      dialog.setPositiveButton(action, (d, w) -> submit(
          () -> app.venues.link(session, order, use.linked() ? null : use),
          use.linked() ? "已解除关联" : "已关联活动"));
    }
    dialog.show();
  }
}
