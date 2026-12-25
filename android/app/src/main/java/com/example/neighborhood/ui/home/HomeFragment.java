package com.example.neighborhood.ui.home;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import com.example.neighborhood.R;
import com.example.neighborhood.model.Session;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.example.neighborhood.ui.activity.ActivityListFragment;
import com.example.neighborhood.ui.common.ScreenFragment;
import com.example.neighborhood.ui.common.Views;
import com.example.neighborhood.ui.workspace.WorkspaceFragment;

public final class HomeFragment extends ScreenFragment<Session> {
  private GardenGlass glass;
  private HomeNavigation navigation;
  private SosButton sos;
  private LinearLayout page;
  private AlertDialog dialog;
  private static final int WHITE = Color.WHITE;
  private static final int SECONDARY = 0xFFF0F6F3;

  @Override protected String title() { return "邻里共治"; }
  @Override protected Session loadData() {
    app.accounts.refresh(session);
    return session;
  }

  @Override public void onViewCreated(@NonNull View view, Bundle state) {
    glass = new GardenGlass(requireActivity().findViewById(R.id.root));
    super.onViewCreated(view, state);
    if (session == null) return;
    ((View) binding.toolbarTitle.getParent()).setVisibility(View.GONE);
    binding.error.setTextColor(WHITE);
    binding.scroll.removeView(binding.body);
    page = new LinearLayout(requireContext());
    page.setOrientation(LinearLayout.VERTICAL);
    page.setPadding(dp(20), dp(14), dp(20), dp(18));
    binding.scroll.addView(page);
    addEmergency();
    LinearLayout greeting = row(page);
    String name = session.nickname;
    if ("邻居小林".equals(name)) name = "小林";
    greeting.addView(artTitle("你好，" + name, 35), new LinearLayout.LayoutParams(-1, -2));
    greeting.setPadding(0, dp(10), 0, dp(18));
    if (session.role == Session.Role.RESIDENT)
      shortcut("我要报事", "记录问题 · 跟进处理", R.drawable.home_wrench,
        () -> host().<BottomNavigationView>findViewById(R.id.navigation).setSelectedItemId(R.id.nav_orders));
    shortcut("社区活动", "发现活动 · 邻里共创", R.drawable.home_ball,
        () -> open(ActivityListFragment.create("all")));
    TextView newsTitle = artTitle("社区新闻", 27);
    newsTitle.setPadding(0, dp(8), 0, dp(10));
    page.addView(newsTitle);
    binding.body.setPadding(0, 0, 0, 0);
    page.addView(binding.body);
    binding.scroll.setOnScrollChangeListener((View v, int x, int y, int oldX, int oldY) -> {
      for (int i = 0; i < page.getChildCount(); i++) page.getChildAt(i).invalidate();
      for (int i = 0; i < binding.body.getChildCount(); i++) binding.body.getChildAt(i).invalidate();
    });
  }

  @Override public void onStart() {
    super.onStart();
    if (session != null) navigation = new HomeNavigation(requireActivity().findViewById(R.id.root),
        requireActivity().findViewById(R.id.navigation), glass);
  }
  @Override public void onStop() {
    if (navigation != null) navigation.restore();
    navigation = null;
    if (sos != null) sos.cancelHold();
    super.onStop();
  }
  @Override public void onDestroyView() {
    if (dialog != null) dialog.dismiss();
    dialog = null;
    sos = null;
    page = null;
    glass = null;
    super.onDestroyView();
  }

  private int dp(int size) { return Views.dp(requireContext(), size); }

  private TextView label(String text, int size, int color, boolean bold) {
    TextView view = new TextView(requireContext());
    view.setText(text);
    view.setTextSize(size);
    view.setTextColor(color);
    if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
    return view;
  }

  private LinearLayout pane(LinearLayout parent) {
    LinearLayout card = new LinearLayout(requireContext());
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(glass.pane(card, 22, GardenGlass.GLASS_TINT));
    card.setPadding(dp(18), dp(12), dp(18), dp(12));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.bottomMargin = dp(12);
    parent.addView(card, lp);
    return card;
  }

  private LinearLayout row(LinearLayout parent) {
    LinearLayout row = new LinearLayout(requireContext());
    row.setGravity(Gravity.CENTER_VERTICAL);
    parent.addView(row, -1, -2);
    return row;
  }

  private void shortcut(String title, String caption, int icon, Runnable openPage) {
    LinearLayout card = pane(page);
    LinearLayout top = row(card);
    top.addView(label(title, 21, WHITE, true));
    ImageView pictogram = new ImageView(requireContext());
    pictogram.setImageResource(icon);
    LinearLayout.LayoutParams iconSize = new LinearLayout.LayoutParams(dp(24), dp(24));
    iconSize.leftMargin = dp(10);
    top.addView(pictogram, iconSize);
    TextView arrow = label("↗", 22, WHITE, false);
    arrow.setGravity(Gravity.END);
    top.addView(arrow, new LinearLayout.LayoutParams(0, -2, 1));
    TextView detail = label(caption, 15, SECONDARY, false);
    detail.setPadding(0, dp(6), 0, dp(3));
    card.addView(detail);
    card.setFocusable(true);
    card.setOnClickListener(v -> openPage.run());
  }

  private void addEmergency() {
    LinearLayout panel = pane(page);
    panel.setPadding(dp(16), 0, dp(16), 0);
    LinearLayout header = row(panel);
    header.setMinimumHeight(dp(48));
    header.addView(label("紧急求助", 16, WHITE, true), new LinearLayout.LayoutParams(0, -2, 1));
    TextView chevron = label("⌄", 22, WHITE, false);
    header.addView(chevron);
    sos = new SosButton(requireContext(), this::chooseNumber);
    int size = Math.max(dp(142), (int)(sos.getTextSize() * 7));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
    lp.gravity = Gravity.CENTER_HORIZONTAL;
    lp.setMargins(0, dp(8), 0, dp(20));
    panel.addView(sos, lp);
    sos.setVisibility(View.GONE);
    header.setFocusable(true);
    header.setContentDescription("展开紧急求助");
    header.setOnClickListener(v -> {
      boolean expand = sos.getVisibility() != View.VISIBLE;
      sos.cancelHold();
      sos.setVisibility(expand ? View.VISIBLE : View.GONE);
      chevron.setRotation(expand ? 180 : 0);
      header.setContentDescription(expand ? "收起紧急求助" : "展开紧急求助");
    });
  }

  private void chooseNumber() {
    String[] numbers = {"110", "119", "120"};
    dialog = new AlertDialog.Builder(requireContext()).setTitle("选择紧急电话")
        .setItems(new String[]{"报警 110", "火警 119", "急救 120"}, (d, index) -> {
          try {
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + numbers[index])));
          } catch (ActivityNotFoundException error) {
            message("无法打开拨号界面，请用其他电话拨打 " + numbers[index]);
          }
        }).setNegativeButton("取消", null).show();
  }

  private TextView artTitle(String title, int size) {
    TextView heading = label(title, size, WHITE, true);
    heading.setText(HomeLettering.style(title));
    androidx.core.view.ViewCompat.setAccessibilityHeading(heading, true);
    return heading;
  }

  @Override protected void render(Session current) {
    LinearLayout card = pane(binding.body);
    card.setPadding(dp(10), dp(10), dp(10), dp(12));
    NewsCarousel photo = new NewsCarousel(requireContext());
    photo.bind(model.form);
    android.graphics.drawable.GradientDrawable corners = new android.graphics.drawable.GradientDrawable();
    corners.setColor(Color.TRANSPARENT);
    corners.setCornerRadius(dp(14));
    photo.setBackground(corners);
    photo.setClipToOutline(true);
    card.addView(photo, -1, -2);
    TextView caption = label("来了，新闻早班车", 17, WHITE, true);
    caption.setPadding(dp(5), dp(8), dp(5), 0);
    card.addView(caption);
    if (current.role != Session.Role.RESIDENT) button("进入工作台", () -> open(new WorkspaceFragment()));
  }
}
