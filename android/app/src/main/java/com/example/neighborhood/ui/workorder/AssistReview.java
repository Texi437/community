package com.example.neighborhood.ui.workorder;

import android.content.Context;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.example.neighborhood.R;
import com.example.neighborhood.model.DictionaryOption;
import com.example.neighborhood.model.WorkOrderPreview;
import com.example.neighborhood.ui.common.Views;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.*;
import java.util.function.Consumer;

final class AssistReview {
  private final Context context;
  private final List<DictionaryOption> categories;
  private final Map<String, String> current;
  private final Map<String, RadioGroup> groups = new LinkedHashMap<>();

  AssistReview(Context context, List<DictionaryOption> categories, Map<String, String> current) {
    this.context = context;
    this.categories = categories;
    this.current = current;
  }

  static LinearLayout body(Context context) {
    LinearLayout body = new LinearLayout(context);
    body.setOrientation(LinearLayout.VERTICAL);
    int side = Views.dp(context, 22);
    body.setPadding(side, side / 2, side, side / 2);
    return body;
  }

  AlertDialog show(WorkOrderPreview preview, Consumer<Map<String, String>> apply) {
    LinearLayout body = body(context);
    ScrollView scroll = new ScrollView(context);
    scroll.addView(body);
    if (!preview.notice().isEmpty()) Views.text(body, preview.notice(), 14, R.color.danger);
    if (preview.fields().isEmpty()) {
      return new MaterialAlertDialogBuilder(context).setTitle("没有识别出可填内容")
          .setView(scroll).setPositiveButton("返回修改", null).show();
    }
    boolean hasLocation = false;
    for (var field : preview.fields()) {
      String key = field.key();
      String label = formLabel(key);
      boolean location = label == null;
      hasLocation |= location;
      if (location) label = key.equals("层") ? "楼层" : key.equals("号楼") ? "楼栋" : key;
      boolean conflict = field.choices().size() > 1;
      Views.text(body, conflict ? "请确认" + label : label, 16, R.color.ink);
      RadioGroup radios = new RadioGroup(context);
      groups.put(key, radios);
      body.addView(radios);
      String saved = current.getOrDefault(key, "");
      boolean same = field.choices().stream().anyMatch(choice -> choice.value().equals(saved));
      for (var choice : field.choices()) {
        String value = choice.value();
        String display = labelFor(key, value);
        if (!display.isEmpty())
          option(radios, value, display + "\n" + choice.source(), !conflict && (saved.isEmpty() || same));
      }
      if (!saved.isEmpty() && !same) {
        option(radios, saved, "保留原内容 · " + labelFor(key, saved), !conflict);
      } else if (conflict || radios.getChildCount() == 0) {
        option(radios, "", "稍后手动补充", false);
      }
    }
    CheckBox replace = new CheckBox(context);
    if (hasLocation && !current.getOrDefault("location", "").isEmpty()) {
      replace.setText(context.getString(R.string.replace_report_location, current.get("location")));
      body.addView(replace);
    }
    AlertDialog dialog = new MaterialAlertDialogBuilder(context).setTitle("核对填单内容")
        .setView(scroll).setNegativeButton("取消", null).setPositiveButton("填入表单", null).show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      Map<String, String> changes = new HashMap<>();
      StringBuilder location = new StringBuilder();
      List<String> evidence = new ArrayList<>();
      boolean useLocation = current.getOrDefault("location", "").isEmpty() || replace.isChecked();
      for (var entry : groups.entrySet()) {
        RadioGroup radios = entry.getValue();
        if (radios.getCheckedRadioButtonId() == View.NO_ID) {
          scroll.smoothScrollTo(0, radios.getTop());
          Toast.makeText(context, "请选择有分歧的内容或稍后手动补充", Toast.LENGTH_SHORT).show();
          return;
        }
        RadioButton selected = radios.findViewById(radios.getCheckedRadioButtonId());
        String value = (String) selected.getTag();
        if (value.isEmpty()) continue;
        String key = entry.getKey();
        String label = formLabel(key);
        if (label == null) {
          if (!useLocation) continue;
          label = "地点";
          location.append(value);
        } else {
          changes.put(key, value);
        }
        if (!value.equals(current.get(key))) evidence.add(label + " · " + selected.getText());
      }
      if (location.length() > 0) changes.put("location", location.toString());
      if (!evidence.isEmpty()) changes.put("assist_sources", String.join("\n\n", evidence));
      dialog.dismiss();
      apply.accept(changes);
    });
    return dialog;
  }

  private static String formLabel(String key) {
    return switch (key) {
      case "title" -> "标题";
      case "category" -> "分类";
      case "description" -> "描述问题";
      default -> null;
    };
  }

  private String labelFor(String key, String value) {
    return key.equals("category") ? DictionaryOption.label(categories, value, "") : value;
  }

  private void option(RadioGroup group, String value, String label, boolean selected) {
    RadioButton button = new RadioButton(context);
    button.setId(View.generateViewId());
    button.setTag(value);
    button.setText(label);
    button.setMinHeight(Views.dp(context, 48));
    group.addView(button);
    if (selected) group.check(button.getId());
  }
}
