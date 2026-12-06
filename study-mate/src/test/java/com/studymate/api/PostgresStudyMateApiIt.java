package com.studymate.api;

// AI-generated with OpenAI Codex: PostgreSQL configuration and live HTTP integration scenarios.

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Runs the shared live API scenarios with PostgreSQL in a disposable schema. */
@ActiveProfiles(value = "postgres-api", inheritProfiles = false)
class PostgresStudyMateApiIt extends LiveStudyMateApiTests {

  private static final String SCHEMA = "api_test_" + UUID.randomUUID().toString().replace("-", "");
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static String databaseUrl;
  private static String databaseUser;
  private static String databasePassword;
  private static boolean schemaCreated;

  @Autowired private DataSource dataSource;

  /** Creates an isolated schema before Hibernate starts, with no H2 or production-URL fallback. */
  @DynamicPropertySource
  static void configurePostgres(DynamicPropertyRegistry properties) throws SQLException {
    databaseUrl = requiredEnvironment("POSTGRES_TEST_URL");
    databaseUser = requiredEnvironment("POSTGRES_TEST_USERNAME");
    databasePassword = System.getenv().getOrDefault("POSTGRES_TEST_PASSWORD", "");
    if (!databaseUrl.startsWith("jdbc:postgresql:")) {
      throw new IllegalArgumentException("POSTGRES_TEST_URL must be a PostgreSQL JDBC URL.");
    }
    try (Connection connection =
            DriverManager.getConnection(databaseUrl, databaseUser, databasePassword);
        Statement statement = connection.createStatement()) {
      statement.execute("CREATE SCHEMA " + SCHEMA);
      schemaCreated = true;
    }
    properties.add("spring.datasource.hikari.schema", () -> SCHEMA);
    properties.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
  }

  @Test
  void connectionUsesPostgreSqlAndTheDisposableSchema() throws SQLException {
    try (Connection connection = dataSource.getConnection()) {
      assertEquals("PostgreSQL", connection.getMetaData().getDatabaseProductName());
      assertEquals(SCHEMA, connection.getSchema());
    }
  }

  // AI-generated (OpenAI Codex), reviewed by Kevin Chuang: synchronized duplicate regression.
  // Partitions: RS-06.
  @Test
  void concurrentRegistrationsOfSameIdReturnCreatedAndConflict() throws Exception {
    String studentId = "same-id";
    String request = registrationBody(studentId).toString();
    ExecutorService workers = Executors.newFixedThreadPool(2);
    try {
      Future<HttpResponse<String>> first;
      Future<HttpResponse<String>> second;
      try (Connection blocker = dataSource.getConnection();
          Statement lock = blocker.createStatement()) {
        blocker.setAutoCommit(false);
        lock.execute("LOCK TABLE student IN SHARE MODE");
        try {
          first =
              workers.submit(
                  () -> send("POST", "/api/students", request, null, "application/json"));
          second =
              workers.submit(
                  () -> send("POST", "/api/students", request, null, "application/json"));
          awaitTwoBlockedInserts(blocker);
        } finally {
          blocker.rollback();
        }
      }

      List<HttpResponse<String>> responses =
          List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
      assertEquals(1, countStudents(studentId));
      assertEquals(
          List.of(201, 409), responses.stream().map(HttpResponse::statusCode).sorted().toList());
      HttpResponse<String> conflict =
          responses.stream()
              .filter(response -> response.statusCode() == 409)
              .findFirst()
              .orElseThrow();
      assertEquals("Student ID already registered", conflict.body());
    } finally {
      workers.shutdownNow();
    }
  }

  private static void awaitTwoBlockedInserts(Connection blocker) throws Exception {
    // SHARE permits duplicate-check SELECTs. Both INSERTs must wait for RowExclusiveLock.
    String sql =
        """
        SELECT count(*) FROM pg_locks
        WHERE relation = 'student'::regclass AND mode = 'RowExclusiveLock' AND NOT granted
        """;
    long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    try (Statement statement = blocker.createStatement()) {
      while (System.nanoTime() < deadline) {
        try (ResultSet result = statement.executeQuery(sql)) {
          result.next();
          if (result.getInt(1) == 2) {
            return;
          }
        }
        Thread.sleep(20);
      }
    }
    throw new AssertionError(
        "Both registration inserts must reach PostgreSQL before releasing lock");
  }

  // AI-generated (OpenAI Codex), reviewed by Kevin Chuang: PostgreSQL column boundaries.
  // Partitions: RS-04.
  @ParameterizedTest
  @CsvSource({"studentId,student_id", "name,name", "email,email", "school,school", "major,major"})
  void registrationAtPostgresTextColumnBoundaries(String field, String column) throws Exception {
    int limit;
    try (Connection connection = dataSource.getConnection();
        ResultSet columns = connection.getMetaData().getColumns(null, SCHEMA, "student", column)) {
      assertTrue(columns.next());
      limit = columns.getInt("COLUMN_SIZE");
    }
    for (int offset : List.of(-1, 0, 1)) {
      String value = "a".repeat(limit + offset);
      ObjectNode request = registrationBody("length-" + offset).put(field, value);
      String studentId = request.get("studentId").asString();
      HttpResponse<String> response =
          send("POST", "/api/students", request.toString(), null, "application/json");
      if (offset <= 0) {
        assertEquals(201, response.statusCode(), response.body());
        assertEquals(value, JSON.readTree(response.body()).get(field).asString());
        assertEquals(1, countStudents(studentId));
      } else {
        assertEquals(400, response.statusCode(), response.body());
        assertEquals("Invalid student information", response.body());
        assertEquals(0, countStudents(studentId));
      }
    }
  }

  // AI-generated (OpenAI Codex), reviewed by Kevin Chuang: supplementary code points.
  // Partitions: RS-05.
  @Test
  void registrationCountsUnicodeCodePointsAtTextBoundary() throws Exception {
    String character = "🎓";
    String atLimit = character.repeat(255);
    ObjectNode request = registrationBody("unicode-at-limit").put("name", atLimit);

    HttpResponse<String> accepted =
        send("POST", "/api/students", request.toString(), null, "application/json");

    assertEquals(201, accepted.statusCode(), accepted.body());
    assertEquals(atLimit, JSON.readTree(accepted.body()).get("name").asString());
    assertEquals(1, countStudents("unicode-at-limit"));

    request.put("studentId", "unicode-over-limit").put("name", atLimit + character);
    HttpResponse<String> rejected =
        send("POST", "/api/students", request.toString(), null, "application/json");

    assertEquals(400, rejected.statusCode(), rejected.body());
    assertEquals("Invalid student information", rejected.body());
    assertEquals(0, countStudents("unicode-over-limit"));
  }

  // AI-generated (OpenAI Codex), reviewed by Kevin Chuang: unrelated uniqueness errors.
  // Partitions: RS-15.
  @Test
  void registrationDoesNotTranslateUnrelatedUniqueConstraint() throws Exception {
    try (Connection connection = dataSource.getConnection();
        Statement statement = connection.createStatement()) {
      statement.execute("ALTER TABLE student ADD CONSTRAINT test_email_key UNIQUE (email)");
      try {
        registerStudent("first-email");
        String request = registrationBody("second-email").toString();

        HttpResponse<String> response =
            send("POST", "/api/students", request, null, "application/json");

        assertEquals(500, response.statusCode(), response.body());
        assertEquals(1, countStudents("first-email"));
        assertEquals(0, countStudents("second-email"));
      } finally {
        statement.execute("ALTER TABLE student DROP CONSTRAINT test_email_key");
      }
    }
  }

  private int countStudents(String studentId) throws SQLException {
    try (Connection connection = dataSource.getConnection();
        PreparedStatement count =
            connection.prepareStatement("SELECT count(*) FROM student WHERE student_id = ?")) {
      count.setString(1, studentId);
      try (ResultSet result = count.executeQuery()) {
        result.next();
        return result.getInt(1);
      }
    }
  }

  @Test
  void registrationJoinAndLeaveCommitOverHttp() throws Exception {
    JsonNode owner = registerStudent("pg-owner");
    JsonNode member = registerStudent("pg-member");
    String groupRequest =
        """
        {"creatorStudentId":%d,"name":"Postgres group","course":"COMS4156",
         "maxMembers":3,"meetingMode":"ONLINE","studyStyles":["DISCUSSION"],
         "schedules":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}
        """
            .formatted(owner.get("id").asLong());
    String ownerKey = owner.get("apiKey").asString();
    String memberKey = member.get("apiKey").asString();
    HttpResponse<String> created =
        send("POST", "/api/groups", groupRequest, ownerKey, "application/json");
    assertEquals(200, created.statusCode(), created.body());
    long groupId = JSON.readTree(created.body()).get("groupId").asLong();
    String membership =
        "{\"studentId\":" + member.get("id").asLong() + ",\"groupId\":" + groupId + "}";

    for (int attempt = 0; attempt < 2; attempt++) {
      HttpResponse<String> joined =
          send("POST", "/api/join", membership, memberKey, "application/json");
      assertEquals(200, joined.statusCode(), joined.body());
      assertEquals(2, JSON.readTree(joined.body()).get("numMembers").asInt());
    }
    HttpResponse<String> forbidden =
        send("POST", "/api/leave", membership, ownerKey, "application/json");
    assertEquals(403, forbidden.statusCode(), forbidden.body());
    for (int attempt = 0; attempt < 2; attempt++) {
      HttpResponse<String> left =
          send("POST", "/api/leave", membership, memberKey, "application/json");
      assertEquals(200, left.statusCode(), left.body());
      assertEquals(1, JSON.readTree(left.body()).get("numMembers").asInt());
    }

    try (Connection connection = dataSource.getConnection();
        PreparedStatement count =
            connection.prepareStatement("SELECT num_members FROM study_group WHERE group_id = ?");
        PreparedStatement members =
            connection.prepareStatement(
                "SELECT member_ids FROM study_group_member_ids WHERE study_group_group_id = ?")) {
      count.setLong(1, groupId);
      try (ResultSet result = count.executeQuery()) {
        assertTrue(result.next());
        assertEquals(1, result.getInt(1));
      }
      members.setLong(1, groupId);
      try (ResultSet result = members.executeQuery()) {
        assertTrue(result.next());
        assertEquals("pg-owner", result.getString(1));
        assertFalse(result.next());
      }
    }
  }

  /** Registers prerequisites through the actual HTTP endpoint and returns the generated key. */
  private JsonNode registerStudent(String studentId) throws Exception {
    String request = registrationBody(studentId).toString();
    HttpResponse<String> response =
        send("POST", "/api/students", request, null, "application/json");
    assertEquals(201, response.statusCode(), response.body());
    return JSON.readTree(response.body());
  }

  private static ObjectNode registrationBody(String studentId) {
    return JSON.createObjectNode()
        .put("studentId", studentId)
        .put("name", "Postgres Student")
        .put("email", "student@example.test")
        .put("school", "Columbia")
        .put("major", "Computer Science")
        .put("year", 2);
  }

  /** Removes only the generated test schema, including when an HTTP scenario fails. */
  @AfterAll
  static void removeTestSchema() throws SQLException {
    if (schemaCreated) {
      try (Connection connection =
              DriverManager.getConnection(databaseUrl, databaseUser, databasePassword);
          Statement statement = connection.createStatement()) {
        statement.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
      }
    }
  }

  /** Requires explicit test database settings rather than using the application's DB variables. */
  private static String requiredEnvironment(String name) {
    String value = System.getenv(name);
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " is required for PostgreSQL API tests.");
    }
    return value;
  }
}
