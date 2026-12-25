package com.example.neighborhood.ui.workorder;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import androidx.viewpager.widget.*;
import com.example.neighborhood.R;
import com.example.neighborhood.model.WorkOrder;
import com.example.neighborhood.ui.common.CardPager;
import com.example.neighborhood.ui.common.Views;
import com.example.neighborhood.ui.home.HomeLettering;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

final class OrdersDashboard {
  private final LinearLayout body;
  private final Consumer<WorkOrder> detail;
  private final ViewPager pager;
  private final List<WorkOrder> orders;
  OrdersDashboard(LinearLayout body, String name, List<WorkOrder> orders,
      Runnable report, Consumer<WorkOrder> detail) {
    this.body = body;
    this.orders = orders;
    this.detail = detail;
    LinearLayout top = row(body);
    TextView avatar = text("", 26);
    icon(avatar, R.drawable.ic_user);
    top.addView(avatar, dp(46), dp(52));
    LinearLayout welcome = new LinearLayout(body.getContext());
    welcome.setOrientation(LinearLayout.VERTICAL);
    top.addView(welcome, new LinearLayout.LayoutParams(0, -2, 1));
    welcome.addView(text("晴，" + LocalDate.now().format(DateTimeFormatter.ofPattern("M月d日")), 13));
    TextView hello = text("你好，" + name.replace("邻居", ""), 23);
    hello.setText(HomeLettering.style(hello.getText().toString()));
    welcome.addView(hello);
    TextView search = text("⌕", 30);
    search.setGravity(Gravity.CENTER);
    search.setContentDescription("搜索工单");
    top.addView(search, dp(48), dp(48));
    search.setOnClickListener(v -> {
      EditText input = new EditText(body.getContext());
      input.setSingleLine(true);
      input.setHint("搜索工单标题或地点");
      new androidx.appcompat.app.AlertDialog.Builder(body.getContext()).setTitle("搜索我的工单")
          .setView(input).setPositiveButton("搜索", (d, which) -> filter(input.getText().toString()))
          .setNeutralButton("显示全部", (d, which) -> filter("")).setNegativeButton("取消", null).show();
    });
    TextView title = text("任何问题\n我们都会帮助您", 30);
    title.setText(HomeLettering.style(title.getText().toString()));
    title.setLineSpacing(dp(5), 1);
    title.setPadding(0, dp(20), 0, dp(18));
    body.addView(title);
    if (report != null) Views.button(body, "点击反馈问题", report).setMinHeight(dp(56));
    TextView heading = text("我的工单", 24);
    heading.setPadding(0, dp(12), 0, dp(12));
    body.addView(heading);
    pager = CardPager.addTo(body, 330, .25f);
    filter("");

  }
  private void icon(TextView view, int resource) {
    android.graphics.drawable.Drawable icon = androidx.appcompat.content.res.AppCompatResources
        .getDrawable(body.getContext(), resource).mutate();
    icon.setTint(Color.WHITE);
    icon.setBounds(0, 0, dp(16), dp(16));
    view.setCompoundDrawables(icon, null, null, null);
    view.setCompoundDrawablePadding(dp(3));
  }
  private int dp(int size) { return Views.dp(body.getContext(), size); }
  private TextView text(String value, int size) {
    TextView view = new TextView(body.getContext());
    view.setText(value);
    view.setTextColor(Color.WHITE);
    view.setTextSize(size);
    return view;
  }
  private LinearLayout row(LinearLayout parent) {
    LinearLayout row = new LinearLayout(parent.getContext());
    row.setGravity(Gravity.CENTER_VERTICAL);
    parent.addView(row, -1, -2);
    return row;
  }
  private GradientDrawable glass(int radius) {
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(0x66304853);
    bg.setCornerRadius(dp(radius));
    bg.setStroke(dp(1), 0x55FFFFFF);
    return bg;
  }
  private void filter(String query) {
    List<WorkOrder> matches = new ArrayList<>();
    String term = query.trim().toLowerCase(Locale.ROOT);
    for (WorkOrder order : orders)
      if ((order.title + " " + order.location).toLowerCase(Locale.ROOT).contains(term)) matches.add(order);
    pager.setAdapter(new PagerAdapter() {
      @Override public int getCount() { return Math.max(1, matches.size()); }
      @Override public boolean isViewFromObject(View view, Object object) { return view == object; }
      @Override public Object instantiateItem(ViewGroup container, int position) {
        LinearLayout card = new LinearLayout(body.getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(glass(24));
        if (matches.isEmpty()) card.addView(text("暂无相关工单", 18));
        else {
          WorkOrder order = matches.get(position);
          LinearLayout header = row(card);
          header.addView(text(order.title, 20), new LinearLayout.LayoutParams(0, -2, 1));
          header.addView(text(order.statusLabel(), 12));
          ImageView image = new ImageView(body.getContext());
          image.setScaleType(ImageView.ScaleType.CENTER_CROP);
          image.setBackground(glass(16));
          image.setClipToOutline(true);
          image.setContentDescription(order.title + "的现场图片");
          if (!order.imagePaths.isEmpty()) image.setImageURI(android.net.Uri.parse(order.imagePaths.get(0)));
          else image.setImageResource(R.drawable.home_wrench);
          LinearLayout.LayoutParams photo = new LinearLayout.LayoutParams(-1, 0, 1);
          photo.setMargins(0, dp(12), 0, dp(10));
          card.addView(image, photo);
          LinearLayout footer = row(card);
          TextView assignee = text(order.assigneeName.isEmpty() ? "未指派" : "处理人：" + order.assigneeName, 14);
          assignee.setSingleLine(true);
          assignee.setEllipsize(android.text.TextUtils.TruncateAt.END);
          footer.addView(assignee, new LinearLayout.LayoutParams(0, -2, 1));
          TextView date = text(Instant.ofEpochMilli(order.createdAt).atZone(ZoneId.systemDefault())
              .format(DateTimeFormatter.ofPattern("M月d日")), 14);
          date.setGravity(Gravity.END);
          footer.addView(date);
          card.setOnClickListener(v -> detail.accept(order));
        }
        container.addView(card);
        return card;
      }
      @Override public void destroyItem(ViewGroup container, int position, Object object) {
        container.removeView((View) object);
      }
    });
  }
}
