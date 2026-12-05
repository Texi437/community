package cn.linli.interest;

import cn.linli.auth.AuthService;
import cn.linli.auth.AuthenticatedUser;
import cn.linli.auth.ProfileMapper;
import cn.linli.common.ApiExceptionHandler;
import cn.linli.config.SecurityConfig;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = InterestController.class, properties = {
    "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
    "spring.jackson.deserialization.accept-float-as-int=false"
})
@ContextConfiguration(classes = {InterestController.class, InterestService.class, OpportunityService.class,
    RecommendationService.class, SecurityConfig.class, ApiExceptionHandler.class})
class RecommendationIntegrationTest {
    private static final long RESIDENT = 11;
    private static final String TOKEN = "Bearer fcm-fixture-token";
    private static final List<String> TOPICS = List.of(
        "VOLUNTEERING", "READING", "FITNESS", "DANCE", "ENVIRONMENT", "MUTUAL_HELP"
    );
    private static final String MIXED = """
        {"strengths":{"VOLUNTEERING":3,"READING":3,"FITNESS":1,"DANCE":1,"ENVIRONMENT":3,"MUTUAL_HELP":4}}
        """;
    private static final Instant SLOT = Instant.parse("2030-01-05T01:00:00Z");

    @Autowired MockMvc mvc;
    @Autowired RecommendationService recommendations;
    @MockitoBean InterestMapper mapper;
    @MockitoBean ProfileMapper profiles;
    @MockitoBean AuthService auth;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean PlatformTransactionManager transactions;
    @MockitoBean TaskScheduler scheduler;

    private final Map<String, Integer> saved = new LinkedHashMap<>();

    @BeforeEach
    void isolateRequests() {
        when(auth.authenticateToken("fcm-fixture-token")).thenReturn(
            new AuthenticatedUser(RESIDENT, "fixture", "Fixture", "RESIDENT", "dummy"));
        when(mapper.activeResident(RESIDENT)).thenReturn(true);
        when(mapper.hasResidentProfile(RESIDENT)).thenReturn(true);
        when(profiles.lockActiveUser(RESIDENT)).thenReturn(RESIDENT);
        when(mapper.topics()).thenReturn(TOPICS.stream().map(code -> new InterestDtos.Topic(code, code, 1)).toList());

        saved.putAll(Map.of("VOLUNTEERING", 3, "READING", 3, "FITNESS", 1,
            "DANCE", 1, "ENVIRONMENT", 3, "MUTUAL_HELP", 4));
        when(mapper.interests(RESIDENT)).thenAnswer(ignored -> saved.entrySet().stream()
            .map(entry -> new InterestMapper.InterestRow(entry.getKey(), entry.getValue())).toList());
        doAnswer(ignored -> { saved.clear(); return null; }).when(mapper).deleteInterests(RESIDENT);
        doAnswer(call -> { saved.put(call.getArgument(1), call.getArgument(2)); return null; })
            .when(mapper).insertInterest(eq(RESIDENT), anyString(), anyInt(), any(Instant.class));

        List<InterestMapper.OpportunityRow> candidates = List.of(
            opportunity("ENVIRONMENT", SLOT), opportunity("FITNESS", SLOT), opportunity("READING", SLOT),
            opportunity("DANCE", SLOT.plusSeconds(21_600)), opportunity("MUTUAL_HELP", SLOT.plusSeconds(21_600)),
            opportunity("VOLUNTEERING", SLOT.plusSeconds(21_600)));
        when(mapper.currentOpportunities(isNull(), any(Instant.class))).thenReturn(candidates);
        when(mapper.currentOpportunities(eq(RESIDENT), any(Instant.class))).thenAnswer(ignored -> candidates.stream()
            .filter(row -> saved.getOrDefault(row.topicCode(), 1) != 0).toList());
        when(mapper.trainingInterests()).thenReturn(List.of());
        recommendations.refreshModel();
    }

    @Test
    void existingGetUsesSavedInterestsAndPostUsesTheSubmittedProfile() throws Exception {
        when(mapper.trainingInterests()).thenReturn(syntheticHistory());
        recommendations.refreshModel();

        mvc.perform(get("/api/activity-opportunities").header("Authorization", TOKEN))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].topicCode").value("MUTUAL_HELP"))
            .andExpect(jsonPath("$[1].topicCode").value("READING"))
            .andExpect(jsonPath("$[2].topicCode").value("VOLUNTEERING"))
            .andExpect(jsonPath("$[0].showExactCount").value(false))
            .andExpect(jsonPath("$[0].availableCount").value(nullValue()));

        String edited = MIXED.replace("\"FITNESS\":1", "\"FITNESS\":5");
        mvc.perform(post("/api/fcm/recommendations").header("Authorization", TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content(edited))
            .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("FCM"))
            .andExpect(jsonPath("$.memberships.length()").value(4))
            .andExpect(jsonPath("$.recommendations[0].topicCode").value("FITNESS"))
            .andExpect(jsonPath("$.recommendations[0].availableCount").value(nullValue()));
        assertEquals(1, saved.get("FITNESS"));

        mvc.perform(put("/api/users/me/interests").header("Authorization", TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content(edited))
            .andExpect(status().isOk()).andExpect(jsonPath("$.strengths.FITNESS").value(5));
        mvc.perform(get("/api/activity-opportunities").header("Authorization", TOKEN))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].topicCode").value("FITNESS"));
    }

    @Test
    void previewDoesNotUseAnOlderSavedZeroAndHandlesMissingAndZeroScores() throws Exception {
        saved.put("READING", 0);
        mvc.perform(post("/api/fcm/recommendations").header("Authorization", TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content(MIXED))
            .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("RULE"))
            .andExpect(jsonPath("$.memberships.length()").value(0))
            .andExpect(jsonPath("$.recommendations[0].topicCode").value("MUTUAL_HELP"));
        String body = """
            {"strengths":{"READING":5,"VOLUNTEERING":0}}
            """;
        mvc.perform(post("/api/fcm/recommendations").header("Authorization", TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("RULE"))
            .andExpect(jsonPath("$.memberships.length()").value(0))
            .andExpect(jsonPath("$.recommendations.length()").value(1))
            .andExpect(jsonPath("$.recommendations[0].topicCode").value("READING"));
        assertEquals(0, saved.get("READING"));
        mvc.perform(get("/api/activity-opportunities").header("Authorization", TOKEN))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].topicCode").value("ENVIRONMENT"));
    }

    @Test
    void existingSecurityAndRequestValidationApplyToTheNewRoute() throws Exception {
        mvc.perform(post("/api/fcm/recommendations").contentType(MediaType.APPLICATION_JSON).content(MIXED))
            .andExpect(status().isUnauthorized());
        for (String invalid : List.of("{\"strengths\":{\"FITNESS\":6}}", "{\"strengths\":{\"FITNESS\":1.5}}",
            "{\"strengths\":{\"UNKNOWN\":4}}", "{\"strengths\":{\"FITNESS\":null}}")) {
            mvc.perform(post("/api/fcm/recommendations").header("Authorization", TOKEN)
                    .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest());
        }
        when(mapper.activeResident(RESIDENT)).thenReturn(false);
        mvc.perform(post("/api/fcm/recommendations").header("Authorization", TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content(MIXED))
            .andExpect(status().isForbidden());
    }

    @Test
    void mybatisRegistersTheHistoryQueryAndBindsANullSavedUserForPreview() {
        Configuration configuration = new Configuration();
        configuration.addMapper(InterestMapper.class);
        assertTrue(configuration.hasStatement(InterestMapper.class.getName() + ".trainingInterests"));
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("userId", null);
        parameters.put("now", SLOT);
        var sql = configuration.getMappedStatement(InterestMapper.class.getName() + ".currentOpportunities")
            .getBoundSql(parameters);
        assertTrue(sql.getParameterMappings().stream()
            .anyMatch(value -> value.getProperty().equals("userId") && value.getJdbcType() == JdbcType.BIGINT));
    }

    private static InterestMapper.OpportunityRow opportunity(String topic, Instant start) {
        return new InterestMapper.OpportunityRow(topic, topic, 1L, start, start.plusSeconds(3600), topic, "Fixture",
            4, 3, 2, "RULE", "rule-v1", SLOT.minusSeconds(600), SLOT.plusSeconds(7200));
    }

    private static List<InterestMapper.TrainingInterestRow> syntheticHistory() throws IOException {
        List<InterestMapper.TrainingInterestRow> history = new ArrayList<>();
        try (var reader = new BufferedReader(new InputStreamReader(
                RecommendationIntegrationTest.class.getResourceAsStream("/fcm-ratings.csv"), StandardCharsets.UTF_8))) {
            reader.readLine();
            for (String line; (line = reader.readLine()) != null; ) {
                String[] columns = line.split(",", -1);
                if (!columns[1].equals("TRAIN")) {
                    continue;
                }
                long id = 1000L + Long.parseLong(columns[0].substring(1));
                for (int dimension = 0; dimension < TOPICS.size(); dimension++) {
                    String score = columns[dimension + 2];
                    if (!score.isEmpty()) {
                        history.add(new InterestMapper.TrainingInterestRow(id, TOPICS.get(dimension),
                            Integer.parseInt(score)));
                    }
                }
            }
        }
        return history;
    }
}
