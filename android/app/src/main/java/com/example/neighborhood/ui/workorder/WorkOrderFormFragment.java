package com.example.neighborhood.ui.workorder;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.example.neighborhood.R;
import com.example.neighborhood.data.DraftStore;
import com.example.neighborhood.domain.LegacyLabels;
import com.example.neighborhood.model.DictionaryOption;
import com.example.neighborhood.model.WorkOrder;
import com.example.neighborhood.ui.common.*;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import java.util.*;

public final class WorkOrderFormFragment extends DraftFragment<WorkOrderFormFragment.Data> {
  private static final String INITIAL_CATEGORY = "_initial_category";

  record Data(DraftStore.Draft draft, List<DictionaryOption> categories, String error) {}
  private final ActivityResultLauncher<String> imagePicker =
      registerForActivityResult(
          new ActivityResultContracts.GetMultipleContents(),
          uris -> {
            if (uris.isEmpty()) return;
            String existing = model.form.get("images");
            List<String> paths = new ArrayList<>();
            if (existing != null && !existing.isEmpty())
              paths.addAll(Arrays.asList(existing.split("\n")));
            if (paths.size() + uris.size() > 3) {
              message("最多选择 3 张图片");
              return;
            }
            android.content.Context context = requireContext().getApplicationContext();
            model.execute(
                () -> {
                  for (android.net.Uri uri : uris) paths.add(ImageFiles.importImage(context, uri));
                  Data data = loadData();
                  data.draft().put("_imported_images", String.join("\n", paths));
                  return data;
                },
                "图片已添加");
          });

  public static WorkOrderFormFragment forCategory(String code) {
    WorkOrderFormFragment fragment = new WorkOrderFormFragment();
    Bundle args = new Bundle();
    args.putString(INITIAL_CATEGORY, code);
    fragment.setArguments(args);
    return fragment;
  }

  @Override
  protected String title() {
    return "新建报事";
  }

  @Override
  protected String draftKind() {
    return "work_order";
  }

  @Override
  protected Data loadData() {
    DraftStore.Draft draft = loadDraft();
    try {
      return new Data(draft, app.workOrders.categories(session), null);
    } catch (IllegalStateException error) {
      return new Data(draft, List.of(), error.getMessage());
    }
  }

  @Override
  protected void render(Data data) {
    DraftStore.Draft draft = data.draft();
    if (draft.containsKey("_imported_images"))
      model.form.set("images", draft.remove("_imported_images"));
    restore(draft);
    if (!model.form.contains("request_id"))
      model.form.set("request_id", UUID.randomUUID().toString());
    heading("说说遇到的问题", null);
    Views.field(binding.body, "标题", "title", "", model.form, InputType.TYPE_CLASS_TEXT);
    if (!data.categories().isEmpty()) showCategories(data.categories());
    Views.field(binding.body, "问题地点", "location", "", model.form, InputType.TYPE_CLASS_TEXT);
    Views.field(
            binding.body,
            "描述问题",
            "description",
            "",
            model.form,
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        .setMinLines(3);
    String imagePaths = model.form.get("images");
    if (imagePaths != null && !imagePaths.isEmpty())
      Views.images(binding.body, Arrays.asList(imagePaths.split("\n")));
    button("添加图片（最多 3 张）", () -> imagePicker.launch("image/*"));
    if (imagePaths != null && !imagePaths.isEmpty())
      button(
          "移除所有图片",
          () -> {
            model.form.set("images", "");
            refresh();
          });
    button("保存草稿", this::saveDraft);
    if (data.categories().isEmpty()) {
      Views.card(binding.body, "", "分类暂不可用", data.error() == null ? "请刷新后再提交" : data.error(), null);
      return;
    }
    button(
        "提交诉求",
        () -> {
          String category = model.form.get("category");
          if (data.categories().stream().noneMatch(option -> option.code.equals(category))) {
            message("原事项分类已停用，请重新选择");
            return;
          }
          DraftStore.Draft values = currentDraft();
          WorkOrder order = new WorkOrder();
          order.clientRequestId = values.get("request_id");
          order.title = values.get("title");
          order.category = category;
          order.location = values.get("location");
          order.description = values.get("description");
          String paths = values.getOrDefault("images", "");
          if (!paths.isEmpty()) order.imagePaths.addAll(Arrays.asList(paths.split("\n")));
          submit(
              () -> {
                for (String path : order.imagePaths)
                  if (!new java.io.File(path).isFile())
                    throw new IllegalStateException("草稿图片已丢失，请重新选择");
                app.workOrders.create(session, order);
                app.drafts.clear(session, draftKind());
              },
              "诉求已提交");
        });
  }

  private void showCategories(List<DictionaryOption> categories) {
    Views.text(binding.body, "事项分类", 14, R.color.ink);
    String saved = model.form.get("category");
    int selected;
    if (saved == null) {
      Bundle args = getArguments();
      String requestedCode = args == null ? "" : args.getString(INITIAL_CATEGORY, "");
      selected = Math.max(0, DictionaryOption.indexOf(categories, requestedCode, requestedCode));
    } else {
      selected = DictionaryOption.indexOf(categories, LegacyLabels.categoryCode(saved), saved);
    }
    ChipGroup choices = new ChipGroup(requireContext());
    choices.setSingleSelection(true);
    choices.setSelectionRequired(true);
    for (int i = 0; i < categories.size(); i++) {
      DictionaryOption option = categories.get(i);
      Chip chip = new Chip(requireContext());
      chip.setId(View.generateViewId());
      chip.setText(option.label);
      chip.setCheckable(true);
      chip.setOnCheckedChangeListener(
          (view, checked) -> {
            if (checked) model.form.set("category", option.code);
          });
      choices.addView(chip);
      if (i == selected) chip.setChecked(true);
    }
    binding.body.addView(choices);
    if (selected < 0) {
      Views.text(binding.body, "草稿中的原分类已停用，请重新选择", 14, R.color.danger);
    }
  }

  @Override
  protected void onSuccess(String message) {
    if (message.equals("诉求已提交")) {
      leave();
      return;
    }
    super.onSuccess(message);
  }
}
