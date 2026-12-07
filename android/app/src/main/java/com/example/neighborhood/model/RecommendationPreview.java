package com.example.neighborhood.model;

import java.util.List;

public record RecommendationPreview(Mode mode, List<Opportunity> recommendations) {
  public enum Mode {
    RULE,
    FCM
  }
}
