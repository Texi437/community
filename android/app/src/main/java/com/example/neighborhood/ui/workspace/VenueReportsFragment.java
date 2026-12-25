package com.example.neighborhood.ui.workspace;

import android.os.Bundle;
import com.example.neighborhood.model.OpportunityBoard.Report;
import com.example.neighborhood.model.OpportunityBoard.Use;
import com.example.neighborhood.ui.common.ScreenFragment;
import com.example.neighborhood.ui.common.Views;
import com.example.neighborhood.ui.workorder.WorkOrderDetailFragment;
import java.util.List;

public final class VenueReportsFragment extends ScreenFragment<List<Report>> {
  static VenueReportsFragment create(Use use) {
    var fragment = new VenueReportsFragment();
    var args = new Bundle();
    args.putString("kind", use.kind());
    args.putString("id", use.id());
    fragment.setArguments(args);
    return fragment;
  }

  @Override protected String title() {
    return "关联工单";
  }

  @Override protected List<Report> loadData() {
    var args = requireArguments();
    return app.venues.reports(session, args.getString("kind"), args.getString("id"));
  }

  @Override protected void render(List<Report> reports) {
    if (reports.isEmpty()) Views.card(binding.body, "", "暂无可查看的工单", null, null);
    for (var row : reports) {
      Views.card(binding.body, row.status(), row.title(), null,
          () -> open(WorkOrderDetailFragment.create(row.id())));
    }
  }
}
