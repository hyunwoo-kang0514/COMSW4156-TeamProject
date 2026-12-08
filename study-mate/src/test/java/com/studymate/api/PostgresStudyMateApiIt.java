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

  // AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah: preference endpoints over
  // HTTP against PostgreSQL. Partitions: PA2, PA7, PA11, PS2 (create, replace, update, read).
  @Test
  void preferenceCreateReplaceUpdateAndReadCommitToPostgres() throws Exception {
    JsonNode alice = registerStudent("pg-pref-alice");
    long aliceId = alice.get("id").asLong();
    String aliceKey = alice.get("apiKey").asString();

    HttpResponse<String> created =
        send("POST", "/api/", preferenceBody(aliceId).toString(), aliceKey, "application/json");
    assertEquals(201, created.statusCode(), created.body());
    ObjectNode replacement = preferenceBody(aliceId).put("course", "PG-MATH");
    HttpResponse<String> replaced =
        send("POST", "/api/", replacement.toString(), aliceKey, "application/json");
    assertEquals(201, replaced.statusCode(), replaced.body());
    assertEquals(1, countPreferences(aliceId));
    assertEquals("PG-MATH", storedPreferenceColumn(aliceId, "course"));

    ObjectNode update = preferenceBody(aliceId).put("meetingMode", "HYBRID");
    update.put("preferredGroupSize", 5);
    HttpResponse<String> updated =
        send("PUT", "/api/" + aliceId, update.toString(), aliceKey, "application/json");
    assertEquals(200, updated.statusCode(), updated.body());

    HttpResponse<String> reread = send("GET", "/api/" + aliceId, null, aliceKey, null);
    assertEquals(200, reread.statusCode(), reread.body());
    JsonNode body = JSON.readTree(reread.body());
    assertEquals("HYBRID", body.get("meetingMode").asString());
    assertEquals(5, body.get("preferredGroupSize").asInt());
    assertEquals("Collaborative", body.get("studyStyles").get(0).asString());
    assertEquals("HYBRID", storedPreferenceColumn(aliceId, "meeting_mode"));
    assertEquals("5", storedPreferenceColumn(aliceId, "preferred_group_size"));
  }

  // AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah: group-size boundaries.
  // Partitions: PS7a, PS7b (2 and 5 accepted; 1 and 6, the maximum group size, rejected).
  @ParameterizedTest
  @CsvSource({"1,400", "2,201", "5,201", "6,400"})
  void preferenceGroupSizeBoundaries(int size, int expectedStatus) throws Exception {
    JsonNode student = registerStudent("pg-pref-size-" + size);
    long studentId = student.get("id").asLong();
    ObjectNode body = preferenceBody(studentId).put("preferredGroupSize", size);

    HttpResponse<String> response =
        send(
            "POST",
            "/api/",
            body.toString(),
            student.get("apiKey").asString(),
            "application/json");

    assertEquals(expectedStatus, response.statusCode(), response.body());
    assertEquals(expectedStatus == 201 ? 1 : 0, countPreferences(studentId));
  }

  // AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah: the course column limit is
  // checked by the service, so a value one character too long is a 400, not a database error.
  // Partitions: PS5b, PS5c.
  @Test
  void preferenceCourseAtPostgresColumnBoundary() throws Exception {
    int limit;
    try (Connection connection = dataSource.getConnection();
        ResultSet columns =
            connection.getMetaData().getColumns(null, SCHEMA, "preference", "course")) {
      assertTrue(columns.next());
      limit = columns.getInt("COLUMN_SIZE");
    }
    JsonNode student = registerStudent("pg-pref-course");
    long studentId = student.get("id").asLong();
    String key = student.get("apiKey").asString();
    for (int offset : List.of(-1, 0, 1)) {
      String course = "c".repeat(limit + offset);
      ObjectNode body = preferenceBody(studentId).put("course", course);

      HttpResponse<String> response =
          send("POST", "/api/", body.toString(), key, "application/json");

      if (offset <= 0) {
        assertEquals(201, response.statusCode(), response.body());
        assertEquals(course, storedPreferenceColumn(studentId, "course"));
      } else {
        assertEquals(400, response.statusCode(), response.body());
        assertEquals("c".repeat(limit), storedPreferenceColumn(studentId, "course"));
      }
    }
  }

  // AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah: unknown student and invalid
  // values store nothing. Partitions: PA4, PA5, PA9, PA12.
  @Test
  void preferenceForUnknownStudentOrWithInvalidValuesStoresNothing() throws Exception {
    JsonNode student = registerStudent("pg-pref-invalid");
    long studentId = student.get("id").asLong();
    String key = student.get("apiKey").asString();
    long missingId = studentId + 1000;

    String missing = preferenceBody(missingId).toString();
    assertEquals(404, send("POST", "/api/", missing, key, "application/json").statusCode());
    assertEquals(
        404, send("PUT", "/api/" + missingId, missing, key, "application/json").statusCode());
    assertEquals(404, send("GET", "/api/" + studentId, null, key, null).statusCode());
    String invalid = preferenceBody(studentId).put("meetingMode", "online").toString();
    assertEquals(400, send("POST", "/api/", invalid, key, "application/json").statusCode());
    assertEquals(0, countPreferences(studentId));
    assertEquals(0, countPreferences(missingId));
  }

  /** A valid preference body: PG-COURSE, ONLINE, size 3, Collaborative, Monday 14:00-16:00. */
  private static ObjectNode preferenceBody(long studentId) {
    return (ObjectNode)
        JSON.readTree(
            """
            {"id":%d,"course":"PG-COURSE","meetingMode":"ONLINE","preferredGroupSize":3,
             "studyStyles":["Collaborative"],
             "availableTimes":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}
            """
                .formatted(studentId));
  }

  private int countPreferences(long studentId) throws SQLException {
    try (Connection connection = dataSource.getConnection();
        PreparedStatement count =
            connection.prepareStatement("SELECT count(*) FROM preference WHERE student_id = ?")) {
      count.setLong(1, studentId);
      try (ResultSet result = count.executeQuery()) {
        result.next();
        return result.getInt(1);
      }
    }
  }

  /** Reads one column of the stored preference row as text, straight from PostgreSQL. */
  private String storedPreferenceColumn(long studentId, String column) throws SQLException {
    String sql = "SELECT " + column + "::text FROM preference WHERE student_id = ?";
    try (Connection connection = dataSource.getConnection();
        PreparedStatement query = connection.prepareStatement(sql)) {
      query.setLong(1, studentId);
      try (ResultSet result = query.executeQuery()) {
        assertTrue(result.next());
        return result.getString(1);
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
