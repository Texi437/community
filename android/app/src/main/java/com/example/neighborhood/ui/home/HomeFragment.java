package com.example.neighborhood.ui.home;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.example.neighborhood.R;
import com.example.neighborhood.model.Session;
import com.example.neighborhood.model.WorkOrder;
import com.example.neighborhood.ui.activity.ActivityListFragment;
import com.example.neighborhood.ui.common.ScreenFragment;
import com.example.neighborhood.ui.common.Views;
import com.example.neighborhood.ui.workorder.WorkOrderDetailFragment;
import com.example.neighborhood.ui.workorder.WorkOrderFormFragment;
import com.example.neighborhood.ui.workspace.WorkspaceFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;

public final class HomeFragment extends ScreenFragment<List<WorkOrder>> {
  private TextView greeting;
  private AlertDialog emergencyDialog;

  @Override
  protected String title() {
    return "邻里共治";
  }

  @Override
  protected List<WorkOrder> loadData() {
    app.accounts.refresh(session);
    return app.workOrders.list(session, false);
  }

  @Override
  protected void renderHeader() {
    binding.header.setVisibility(View.VISIBLE);
    greeting =
        Views.photoHeader(
            binding.header, R.drawable.community_garden, getString(R.string.greeting, session.nickname));
    Views.card(
        binding.header,
        null,
        getString(R.string.emergency_help),
        "选择报警、消防或急救电话",
        this::showEmergencyNumbers);
  }

  @Override
  protected void render(List<WorkOrder> orders) {
    greeting.setText(getString(R.string.greeting, session.nickname));
    if (session.role == Session.Role.RESIDENT)
      Views.card(
          binding.body, "社区服务", "我要报事", "记录问题 · 跟进处理", () -> open(new WorkOrderFormFragment()));
    Views.card(
        binding.body, "邻里生活", "社区活动", "查看活动与共同兴趣", () -> open(ActivityListFragment.create("all")));
    Views.text(binding.body, "我的最新工单", 18, R.color.ink);
    if (orders.isEmpty())
      Views.card(
          binding.body,
          "",
          "还没有提交的诉求",
          null,
          session.role == Session.Role.RESIDENT ? () -> open(new WorkOrderFormFragment()) : null);
    for (WorkOrder order : orders.subList(0, Math.min(2, orders.size())))
      Views.card(
          binding.body,
          order.status.label,
          order.title,
          order.location,
          () -> open(WorkOrderDetailFragment.create(order.id)));
    if (session.role != Session.Role.RESIDENT) button("进入工作台", () -> open(new WorkspaceFragment()));
  }

  private void showEmergencyNumbers() {
    String[] numbers = {"110", "119", "120"};
    String[] labels = {
      getString(R.string.emergency_police, numbers[0]),
      getString(R.string.emergency_fire, numbers[1]),
      getString(R.string.emergency_medical, numbers[2])
    };
    emergencyDialog =
        new MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.emergency_help)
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
  public void onDestroyView() {
    if (emergencyDialog != null) emergencyDialog.dismiss();
    emergencyDialog = null;
    greeting = null;
    super.onDestroyView();
  }
}
