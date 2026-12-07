package com.example.neighborhood.ui.workorder;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import androidx.appcompat.widget.SearchView;
import com.example.neighborhood.R;
import com.example.neighborhood.databinding.WorkOrderListContentBinding;
import com.example.neighborhood.domain.LegacyLabels;
import com.example.neighborhood.model.Session;
import com.example.neighborhood.model.WorkOrder;
import com.example.neighborhood.ui.common.CardPager;
import com.example.neighborhood.ui.common.GlassTheme;
import com.example.neighborhood.ui.common.ScreenFragment;
import com.example.neighborhood.ui.common.Times;
import com.example.neighborhood.ui.common.Views;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WorkOrderListFragment extends ScreenFragment<List<WorkOrder>> {
  private static final String QUERY = "order_query";
  private static final String STATUS_POSITION = "order_status_position";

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
  protected int backdrop() {
    return workspace() ? 0 : R.drawable.community_problem;
  }

  @Override
  protected List<WorkOrder> loadData() {
    return app.workOrders.list(session, workspace());
  }

  @Override
  protected void render(List<WorkOrder> orders) {
    if (workspace()) {
      heading(title(), null);
    } else {
      binding.toolbarTitle.setText(null);
      GlassTheme.heading(binding.body, getString(R.string.greeting, session.nickname), 23);
      GlassTheme.heading(binding.body, getString(R.string.order_support_heading), 30);
      if (session.role == Session.Role.RESIDENT)
        button(getString(R.string.order_quick_report), () -> open(WorkOrderFormFragment.forCategory("FACILITY")));
      GlassTheme.heading(binding.body, title(), 24);
    }

    WorkOrderListContentBinding content =
        WorkOrderListContentBinding.inflate(getLayoutInflater(), binding.body, true);
    // 刷新列表或从详情返回时，恢复上次的关键词和状态选项。
    SearchView search = content.orderSearch;
    search.setQuery(model.form.get(QUERY), false);

    WorkOrder.Status[] statuses = WorkOrder.Status.values();
    List<String> labels = new ArrayList<>();
    labels.add(getString(R.string.work_order_status_all));
    for (WorkOrder.Status status : statuses) labels.add(status.label);
    Spinner filter = content.orderStatus;
    Views.setSpinnerItems(filter, labels);
    Integer savedPosition = model.form.get(STATUS_POSITION);
    if (savedPosition != null) filter.setSelection(savedPosition);

    Runnable applyFilters =
        () -> {
          // “全部状态”占第 0 项，后续选项比枚举下标大 1。
          int position = filter.getSelectedItemPosition();
          WorkOrder.Status status = position <= 0 ? null : statuses[position - 1];
          renderOrders(content.orderResults, orders, status, search.getQuery().toString());
        };
    filter.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onNothingSelected(AdapterView<?> parent) {}

          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            model.form.set(STATUS_POSITION, position);
            applyFilters.run();
          }
        });
    search.setOnQueryTextListener(
        new SearchView.OnQueryTextListener() {
          @Override
          public boolean onQueryTextSubmit(String query) {
            search.clearFocus();
            return true;
          }

          @Override
          public boolean onQueryTextChange(String query) {
            model.form.set(QUERY, query);
            applyFilters.run();
            return true;
          }
        });
    applyFilters.run();
  }

  private void renderOrders(
      LinearLayout list, List<WorkOrder> orders, WorkOrder.Status status, String query) {
    // 在已加载的工单中同时筛选状态和关键词。关键词可匹配标题或地点。
    String term = query.trim().toLowerCase(Locale.ROOT);
    List<CardPager.Item> cards = new ArrayList<>();
    for (WorkOrder order : orders) {
      if (status != null && status != order.status) continue;
      if (!order.title.toLowerCase(Locale.ROOT).contains(term)
          && !order.location.toLowerCase(Locale.ROOT).contains(term)) continue;
      String detail = order.category + " · " + Times.format(order.createdAt);
      if (!order.location.isEmpty()) detail += "\n" + order.location;
      cards.add(
          new CardPager.Item(
              order.status.label,
              order.title,
              detail,
              orderArtwork(order.category),
              () -> open(WorkOrderDetailFragment.create(order.id))));
    }
    list.removeAllViews();
    if (cards.isEmpty()) {
      Views.card(list, null, "暂无相关工单", null, null);
    } else if (workspace()) {
      for (CardPager.Item card : cards)
        Views.card(list, card.tag(), card.title(), card.detail(), card.open());
    } else {
      CardPager.show(list, cards);
    }
  }

  private static int orderArtwork(String category) {
    // 列表使用分类配图，工单的现场附件在详情页展示。
    return switch (LegacyLabels.categoryCode(category)) {
      case "FACILITY" -> R.drawable.order_pipe;
      case "ENVIRONMENT" -> R.drawable.order_tree;
      default -> category.contains("绿化") ? R.drawable.order_tree : R.drawable.community_problem;
    };
  }
}
