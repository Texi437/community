package com.example.neighborhood.ui.workorder;

import android.os.Bundle;
import android.widget.Spinner;
import com.example.neighborhood.model.Session;
import com.example.neighborhood.model.WorkOrder;
import com.example.neighborhood.ui.common.*;
import com.example.neighborhood.ui.home.HomeNavigation;
import java.util.*;

public final class WorkOrderListFragment extends ScreenFragment<List<WorkOrder>> {
  private HomeNavigation navigation;

  @Override
  public void onStart() {
    super.onStart();
    if (!workspace() && session != null) {
      navigation = HomeNavigation.attach(requireActivity(), backgroundResource());
    }
  }

  @Override
  public void onStop() {
    if (navigation != null) navigation.restore();
    navigation = null;
    super.onStop();
  }

  public static WorkOrderListFragment create(boolean workspace) {
    WorkOrderListFragment fragment = new WorkOrderListFragment();
    Bundle args = new Bundle();
    args.putBoolean("workspace", workspace);
    fragment.setArguments(args);
    return fragment;
  }

  private boolean workspace() {
    return getArguments() != null && getArguments().getBoolean("workspace");
  }

  @Override
  protected String title() {
    return workspace() ? "工单工作台" : "我的工单";
  }

  @Override
  protected List<WorkOrder> loadData() {
    return app.workOrders.list(session, workspace());
  }

  @Override
  protected void render(List<WorkOrder> orders) {
    if (!workspace()) {
      ((android.view.View) binding.toolbarTitle.getParent()).setVisibility(android.view.View.GONE);
      binding.getRoot().setBackgroundColor(android.graphics.Color.TRANSPARENT);
      new OrdersDashboard(binding.body, session.nickname, orders,
          session.role == Session.Role.RESIDENT
              ? () -> open(WorkOrderFormFragment.forCategory("FACILITY")) : null,
          order -> open(WorkOrderDetailFragment.create(order.id)));
      return;
    }
    heading(title(), "查看并处理职责范围内的事项");
    List<String> labels = new ArrayList<>();
    labels.add("全部状态");
    for (WorkOrder.Status status : WorkOrder.Status.values()) labels.add(status.label);
    Spinner filter = Views.spinner(binding.body, "筛选", labels);
    android.widget.LinearLayout list = new android.widget.LinearLayout(requireContext());
    list.setOrientation(android.widget.LinearLayout.VERTICAL);
    binding.body.addView(list);
    Integer saved = model.form.get("order_status_position");
    if (saved != null) filter.setSelection(saved);
    filter.setOnItemSelectedListener(
        new android.widget.AdapterView.OnItemSelectedListener() {
          public void onNothingSelected(android.widget.AdapterView<?> parent) {}

          public void onItemSelected(
              android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
            model.form.set("order_status_position", position);
            list.removeAllViews();
            int count = 0;
            // 第 0 项为全部状态，其余项按状态枚举排列。
            for (WorkOrder order : orders)
              if (position == 0 || order.status.ordinal() == position - 1) {
                CommunityCards.order(list, order, () -> open(WorkOrderDetailFragment.create(order.id)));
                count++;
              }
            if (count == 0) Views.card(list, "", "暂无相关工单", null, null);
          }
        });
  }
}
