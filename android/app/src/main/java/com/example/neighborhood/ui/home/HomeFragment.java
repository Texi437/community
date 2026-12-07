package com.example.neighborhood.ui.home;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import com.example.neighborhood.R;
import com.example.neighborhood.model.Session;
import com.example.neighborhood.model.WorkOrder;
import com.example.neighborhood.ui.activity.ActivityListFragment;
import com.example.neighborhood.ui.common.GlassTheme;
import com.example.neighborhood.ui.common.ScreenFragment;
import com.example.neighborhood.ui.common.Views;
import com.example.neighborhood.ui.workorder.WorkOrderDetailFragment;
import com.example.neighborhood.ui.workorder.WorkOrderFormFragment;
import com.example.neighborhood.ui.workspace.WorkspaceFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;

public final class HomeFragment extends ScreenFragment<List<WorkOrder>> {
  private TextView greeting;
  private SosButton sos;
  private AlertDialog emergencyDialog;

  @Override
  protected String title() {
    return "邻里共治";
  }

  @Override
  protected int backdrop() {
    return R.drawable.community_garden;
  }

  @Override
  protected List<WorkOrder> loadData() {
    app.accounts.refresh(session);
    return app.workOrders.list(session, false);
  }

  @Override
  protected void renderHeader() {
    LinearLayout header = binding.header;
    header.setVisibility(View.VISIBLE);
    addEmergencyPanel(header);
    greeting = GlassTheme.heading(header, getString(R.string.greeting, session.nickname), 35);
    if (session.role == Session.Role.RESIDENT)
      shortcut(header, "我要报事", "记录问题 · 跟进处理", R.drawable.home_wrench,
          () -> open(new WorkOrderFormFragment()));
    shortcut(header, "社区活动", "查看活动与共同兴趣", R.drawable.home_ball,
        () -> open(ActivityListFragment.create("all")));
    GlassTheme.heading(header, "社区新闻", 26);
    GlassTheme.card(header, null, "社区活动动态", null, R.drawable.community_morning_run,
        () -> open(ActivityListFragment.create("all")));
    binding.scroll.setOnScrollChangeListener(
        (NestedScrollView.OnScrollChangeListener) (view, x, y, previousX, previousY) -> {
          // 卡片随页面滚动时，毛玻璃重新采样下方的园景。
          for (int i = 0; i < header.getChildCount(); i++) header.getChildAt(i).invalidate();
        });
  }

  @Override
  protected void render(List<WorkOrder> orders) {
    greeting.setText(HomeLettering.style(getString(R.string.greeting, session.nickname)));
    GlassTheme.heading(binding.body, "我的最新工单", 22);
    if (orders.isEmpty())
      GlassTheme.card(
          binding.body,
          "",
          "还没有提交的诉求",
          null,
          session.role == Session.Role.RESIDENT ? () -> open(new WorkOrderFormFragment()) : null);
    for (WorkOrder order : orders.subList(0, Math.min(2, orders.size())))
      GlassTheme.card(
          binding.body,
          order.status.label,
          order.title,
          order.location,
          () -> open(WorkOrderDetailFragment.create(order.id)));
    if (session.role != Session.Role.RESIDENT) button("进入工作台", () -> open(new WorkspaceFragment()));
  }

  private LinearLayout pane(LinearLayout parent) {
    LinearLayout panel = new LinearLayout(requireContext());
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(dp(18), dp(12), dp(18), dp(12));
    panel.setBackground(host().glassPane(panel, 22));
    LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
    layout.bottomMargin = dp(12);
    parent.addView(panel, layout);
    return panel;
  }

  private void shortcut(LinearLayout parent, String title, String description, int icon, Runnable open) {
    LinearLayout panel = pane(parent);
    TextView label = Views.text(panel, title, 21, R.color.glass_ink);
    label.setTypeface(null, android.graphics.Typeface.BOLD);
    label.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
    label.setCompoundDrawablePadding(dp(10));
    Views.text(panel, description, 15, R.color.glass_muted);
    panel.setFocusable(true);
    panel.setOnClickListener(view -> open.run());
  }

  private void addEmergencyPanel(LinearLayout parent) {
    LinearLayout panel = pane(parent);
    var emergency =
        Views.button(panel, getString(R.string.emergency_help), () -> {
          boolean expand = sos.getVisibility() != View.VISIBLE;
          sos.cancelHold();
          sos.setVisibility(expand ? View.VISIBLE : View.GONE);
        });
    emergency.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.TRANSPARENT));
    emergency.setTextColor(requireContext().getColor(R.color.glass_ink));
    emergency.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    sos = new SosButton(requireContext(), this::showEmergencyNumbers);
    int size = Math.max(dp(142), Math.round(sos.getTextSize() * 7));
    LinearLayout.LayoutParams center = new LinearLayout.LayoutParams(size, size);
    center.gravity = Gravity.CENTER_HORIZONTAL;
    center.bottomMargin = dp(12);
    panel.addView(sos, center);
    sos.setVisibility(View.GONE);
  }

  private int dp(int size) {
    return Views.dp(requireContext(), size);
  }

  private void showEmergencyNumbers() {
    if (emergencyDialog != null && emergencyDialog.isShowing()) return;
    String[] numbers = {"110", "119", "120"};
    String[] labels = {
      getString(R.string.emergency_police, numbers[0]),
      getString(R.string.emergency_fire, numbers[1]),
      getString(R.string.emergency_medical, numbers[2])
    };
    emergencyDialog =
        new MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.emergency_choose_number)
            .setItems(labels, (dialog, index) -> openDialer(numbers[index]))
            .setNegativeButton(R.string.cancel, null)
            .show();
  }

  private void openDialer(String number) {
    try {
      startActivity(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)));
    } catch (ActivityNotFoundException error) {
      message(getString(R.string.emergency_dial_unavailable, number));
    }
  }

  @Override
  public void onStop() {
    if (sos != null) sos.cancelHold();
    super.onStop();
  }

  @Override
  public void onDestroyView() {
    if (emergencyDialog != null) emergencyDialog.dismiss();
    emergencyDialog = null;
    greeting = null;
    sos = null;
    super.onDestroyView();
  }
}
