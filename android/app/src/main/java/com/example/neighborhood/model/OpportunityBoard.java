package com.example.neighborhood.model;

import java.util.List;

public record OpportunityBoard(List<Option> options, List<Notice> notices) {
  public record Option(String id, String title, String topic, String venueId, String venue,
                       String audience, String mode, String rules, int threshold, int capacity,
                       long start, long end, int interested, String response, boolean ready) {
    public boolean chosen() {
      return "INTERESTED".equals(response) || "CONFIRMED".equals(response);
    }

    public Opportunity draft() {
      Opportunity item = new Opportunity();
      item.title = title;
      item.topicCode = topic;
      item.venueId = venueId;
      item.time = new TimeWindow(start, end);
      return item;
    }
  }

  public record Notice(long id, String opportunity, String title, String message, long start) {}

  public record Report(String id, String title, String status) {}

  public record Use(String id, String kind, String title, String venue, long start, long end,
                    String status, int interested, int confirmed, int capacity, String rules,
                    String handler, int reports, boolean linked) {}
}
