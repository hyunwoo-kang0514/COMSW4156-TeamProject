package com.studymate.api;

// AI-generated (Claude Code): this entire test class was written by AI and reviewed by
// Hyunwoo Kang. See README "AI Documentation".

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.studymate.domain.StudyGroup;
import com.studymate.repository.StudyGroupRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Multiple-client and persistence tests for POST /api/join over real HTTP.
 *
 * <p>What is integrated: a real embedded server on a random port, ApiController, StudentService,
 * StudyGroupService, StudyMateApiService, the JPA repositories and an H2 database of its own (so
 * no data is shared with other test classes). Every student registers through POST /api/students
 * and so gets its own API key, the way separate client instances do. The requests are released
 * together from several threads, and the committed rows are then read back from the database.
 *
 * <p>Partitions: J10 (many clients race for the last seat) and J11 (one client sends the same join
 * several times at once). See the README find/join API partition table.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties =
        "spring.datasource.url=jdbc:h2:mem:concurrent_join;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY,YEAR")
@ActiveProfiles("api")
class ConcurrentJoinApiTests {

  private static final int CLIENTS = 6;
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final HttpClient HTTP =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  private static final AtomicInteger COUNTER = new AtomicInteger();

  @LocalServerPort private int port;
  @Autowired private StudyGroupRepository groups;
  @Autowired private PlatformTransactionManager transactionManager;

  private ExecutorService pool;

  @BeforeEach
  void startPool() {
    pool = Executors.newFixedThreadPool(CLIENTS);
  }

  @AfterEach
  void stopPool() {
    pool.shutdownNow();
  }

  /**
   * J10: a group of max 2 has one open seat and six clients, each with its own key, join at the
   * same moment. Exactly one gets 200, the rest get 400, and the committed row holds 2 members.
   */
  @Test
  void manyClientsRaceForLastSeatAndOnlyOneWins() throws Exception {
    Client owner = register();
    long groupId = createGroup(owner, 2);
    List<Client> clients = new ArrayList<>();
    for (int i = 0; i < CLIENTS; i++) {
      clients.add(register());
    }

    List<Integer> statuses = runTogether(clients, client -> join(client, groupId));

    assertEquals(1, statuses.stream().filter(code -> code == 200).count(), statuses.toString());
    assertEquals(CLIENTS - 1, statuses.stream().filter(code -> code == 400).count());
    StudyGroup stored = readGroup(groupId);
    assertEquals(2, stored.getNumMembers());
    assertEquals(2, stored.getMemberIds().size());
    assertTrue(stored.getMemberIds().contains(owner.studentId()));
  }

  /**
   * J11: one client sends the same join four times at once (for example a retried request). All
   * succeed because join is idempotent, and the student is stored once.
   */
  @Test
  void sameClientJoiningConcurrentlyIsStoredOnce() throws Exception {
    Client owner = register();
    long groupId = createGroup(owner, 5);
    Client member = register();
    List<Client> sameClient = List.of(member, member, member, member);

    List<Integer> statuses = runTogether(sameClient, client -> join(client, groupId));

    assertTrue(statuses.stream().allMatch(code -> code == 200), statuses.toString());
    StudyGroup stored = readGroup(groupId);
    assertEquals(2, stored.getNumMembers());
    assertEquals(2, stored.getMemberIds().size());
    assertEquals(2, new HashSet<>(stored.getMemberIds()).size());
  }

  /** Sends one request per client from its own thread, all released by one start signal. */
  private List<Integer> runTogether(List<Client> clients, Request request) throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Integer>> results = new ArrayList<>();
    for (Client client : clients) {
      Callable<Integer> task =
          () -> {
            start.await();
            return request.send(client);
          };
      results.add(pool.submit(task));
    }
    start.countDown();
    List<Integer> statuses = new ArrayList<>();
    for (Future<Integer> result : results) {
      statuses.add(result.get());
    }
    return statuses;
  }

  /** Reads the committed group, including its lazily loaded member list. */
  private StudyGroup readGroup(long groupId) {
    return new TransactionTemplate(transactionManager)
        .execute(
            status -> {
              StudyGroup group = groups.findById(groupId).orElseThrow();
              group.setMemberIds(new ArrayList<>(group.getMemberIds()));
              return group;
            });
  }

  private int join(Client client, long groupId) throws Exception {
    String body = "{\"studentId\":" + client.id() + ",\"groupId\":" + groupId + "}";
    return post("/api/join", body, client.apiKey()).statusCode();
  }

  private Client register() throws Exception {
    String studentId = "cj-" + COUNTER.incrementAndGet();
    String body =
        """
        {"studentId":"%s","name":"Concurrent Client","email":"%s@example.test",
        "school":"Columbia","major":"Computer Science","year":3}
        """
            .formatted(studentId, studentId);
    HttpResponse<String> response = post("/api/students", body, null);
    assertEquals(201, response.statusCode(), response.body());
    JsonNode json = JSON.readTree(response.body());
    return new Client(json.get("id").asLong(), studentId, json.get("apiKey").asString());
  }

  private long createGroup(Client creator, int maxMembers) throws Exception {
    String body =
        """
        {"creatorStudentId":%d,"name":"Concurrent group","course":"COMS4156","maxMembers":%d,
        "meetingMode":"ONLINE","studyStyles":["DISCUSSION"],
        "schedules":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}
        """
            .formatted(creator.id(), maxMembers);
    HttpResponse<String> response = post("/api/groups", body, creator.apiKey());
    assertEquals(200, response.statusCode(), response.body());
    return JSON.readTree(response.body()).get("groupId").asLong();
  }

  private HttpResponse<String> post(String path, String body, String key) throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + path))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body));
    if (key != null) {
      request.header("X-API-KEY", key);
    }
    return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  /** One client instance: its student's database id, school id and API key. */
  private record Client(long id, String studentId, String apiKey) {}

  /** A request one client sends; returns the HTTP status. */
  @FunctionalInterface
  private interface Request {
    int send(Client client) throws Exception;
  }
}
