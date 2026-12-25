package com.example.neighborhood.ui.home;

import android.app.Activity;
import android.content.res.ColorStateList;
import com.example.neighborhood.R;
import android.graphics.drawable.*;
import android.view.View;
import android.widget.LinearLayout;
import com.example.neighborhood.ui.common.Views;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/** 各主页面共用底栏，离开时恢复切换前的样式。 */
public final class HomeNavigation {
  private final BottomNavigationView nav;
  private final View root;
  private final Drawable pageBackground, navBackground, itemBackground;
  private final ColorStateList icons, labels, ripple;
  private final boolean indicator;
  private final float elevation;
  private final LinearLayout.LayoutParams params;

  public static HomeNavigation attach(Activity activity, int background) {
    View root = activity.findViewById(R.id.root);
    return new HomeNavigation(root, activity.findViewById(R.id.navigation), new GardenGlass(root, background));
  }

  public HomeNavigation(View root, BottomNavigationView nav, GardenGlass glass) {
    this.root = root;
    this.nav = nav;
    pageBackground = root.getBackground();
    navBackground = nav.getBackground();
    itemBackground = nav.getItemBackground();
    icons = nav.getItemIconTintList();
    labels = nav.getItemTextColor();
    indicator = nav.isItemActiveIndicatorEnabled();
    ripple = nav.getItemRippleColor();
    elevation = nav.getElevation();
    params = (LinearLayout.LayoutParams) nav.getLayoutParams();
    root.setBackground(glass.backdrop());
    nav.setBackground(glass.pane(nav, 44, GardenGlass.NAV_TINT));
    nav.setElevation(0);
    LinearLayout.LayoutParams inset = new LinearLayout.LayoutParams(params);
    int margin = Views.dp(nav.getContext(), 14);
    inset.setMargins(margin, 0, margin, margin);
    nav.setLayoutParams(inset);
    nav.setItemIconTintList(ColorStateList.valueOf(0xFFFFFFFF));
    nav.setItemTextColor(ColorStateList.valueOf(0xFFFFFFFF));
    nav.setItemActiveIndicatorEnabled(false);
    GradientDrawable pill = new GradientDrawable();
    pill.setColor(0x4DAADDD0);
    pill.setCornerRadius(Views.dp(nav.getContext(), 40));
    StateListDrawable selected = new StateListDrawable();
    selected.addState(new int[]{android.R.attr.state_checked}, pill);
    selected.addState(new int[]{}, new ColorDrawable(0));
    int gap = Views.dp(nav.getContext(), 5);
    nav.setItemBackground(new InsetDrawable(selected, gap));
  }
  public void restore() {
    root.setBackground(pageBackground);
    nav.setBackground(navBackground);
    nav.setElevation(elevation);
    nav.setLayoutParams(params);
    nav.setItemIconTintList(icons);
    nav.setItemTextColor(labels);
    nav.setItemActiveIndicatorEnabled(indicator);
    nav.setItemBackground(itemBackground);
    if (ripple != null) nav.setItemRippleColor(ripple);
  }
}