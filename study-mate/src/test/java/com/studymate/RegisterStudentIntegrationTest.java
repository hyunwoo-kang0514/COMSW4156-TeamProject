package com.studymate;

// AI-assisted (OpenAI Codex), reviewed by Kevin Chuang: original MockMvc registration tests.
// AI-modified (OpenAI Codex), reviewed by Kevin Chuang: HTTP partitions and persistence checks.

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.studymate.domain.Student;
import com.studymate.repository.StudentRepository;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Integration tests for POST /api/students against the in-memory database. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class RegisterStudentIntegrationTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired private MockMvc mockMvc;

  @Autowired private StudentRepository studentRepository;

  // AI-modified (Claude app), reviewed by Ugorji Benjamin Barrah: year of study is 1 to 5.
  // Partitions: RS-01, RS-08, RS-12.
  @ParameterizedTest
  @ValueSource(ints = {1, 2, 5})
  void registerStudentSuccess(int year) throws Exception {
    ObjectNode request = validRequest().put("year", year);
    long before = studentRepository.count();

    JsonNode response =
        JSON.readTree(
            register(request.toString())
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.studentId").value("test123"))
                .andExpect(jsonPath("$.name").value("Test Student"))
                .andExpect(jsonPath("$.email").value("test@example.com"))
                .andExpect(jsonPath("$.school").value("Columbia"))
                .andExpect(jsonPath("$.major").value("Computer Science"))
                .andExpect(jsonPath("$.year").value(year))
                .andReturn()
                .getResponse()
                .getContentAsString());

    String apiKey = response.get("apiKey").asString();
    assertEquals(4, UUID.fromString(apiKey).version());
    assertEquals(before + 1, studentRepository.count());
    Student saved = studentRepository.findById(response.get("id").asLong()).orElseThrow();
    assertEquals(request.get("studentId").asString(), saved.getStudentId());
    assertEquals(request.get("name").asString(), saved.getName());
    assertEquals(request.get("email").asString(), saved.getEmail());
    assertEquals(request.get("school").asString(), saved.getSchool());
    assertEquals(request.get("major").asString(), saved.getMajor());
    assertEquals(year, saved.getYear());
    assertEquals(apiKey, saved.getApiKey());
  }

  // Partitions: RS-02.
  @ParameterizedTest(name = "{0} is {1}")
  @MethodSource("invalidTextFields")
  void registerStudentWithInvalidTextField(String field, String partition) throws Exception {
    ObjectNode request = validRequest();
    switch (partition) {
      case "missing" -> request.remove(field);
      case "null" -> request.putNull(field);
      case "empty" -> request.put(field, "");
      case "whitespace-only" -> request.put(field, " \t ");
      default -> throw new IllegalArgumentException(partition);
    }

    assertValidationFailure(request);
  }

  static Stream<Arguments> invalidTextFields() {
    return Stream.of("studentId", "name", "email", "school", "major")
        .flatMap(
            field ->
                Stream.of("missing", "null", "empty", "whitespace-only")
                    .map(partition -> Arguments.of(field, partition)));
  }

  // AI-modified (Claude app), reviewed by Ugorji Benjamin Barrah: 6 is now invalid.
  // Partitions: RS-09.
  @ParameterizedTest
  @ValueSource(ints = {-1, 0, 6})
  void registerStudentWithNonPositiveYear(int year) throws Exception {
    assertValidationFailure(validRequest().put("year", year));
  }

  // Partitions: RS-09.
  @Test
  void registerStudentWithMissingYear() throws Exception {
    ObjectNode request = validRequest();
    request.remove("year");

    assertValidationFailure(request);
  }

  // Partitions: RS-11.
  @ParameterizedTest
  @ValueSource(strings = {"", "null", "{", "[]"})
  void registerStudentWithUnreadableBody(String body) throws Exception {
    assertUnreadableBody(body);
  }

  // Partitions: RS-10.
  @ParameterizedTest
  @ValueSource(strings = {"null", "2147483648", "-2147483649", "\"invalid\""})
  void registerStudentWithUnbindableYear(String yearJson) throws Exception {
    ObjectNode request = validRequest();
    request.set("year", JSON.readTree(yearJson));

    assertUnreadableBody(request.toString());
  }

  // Partitions: RS-03.
  @ParameterizedTest
  @ValueSource(strings = {"studentId", "name", "email", "school", "major"})
  void registerStudentWithUnbindableTextField(String field) throws Exception {
    ObjectNode request = validRequest();
    request.set(field, JSON.createArrayNode());

    assertUnreadableBody(request.toString());
  }

  // Partitions: RS-12.
  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void registerStudentRejectsUnsupportedContentType(boolean sendHeader) throws Exception {
    long before = studentRepository.count();
    var request = post("/api/students").content(validRequest().toString());
    if (sendHeader) {
      request.contentType(MediaType.TEXT_PLAIN);
    }

    mockMvc.perform(request).andExpect(status().isUnsupportedMediaType());

    assertEquals(before, studentRepository.count());
  }

  // Partitions: RS-01.
  @Test
  void registerStudentAcceptsNonBlankTextWithoutFormattingRules() throws Exception {
    ObjectNode request =
        validRequest()
            .put("studentId", "x")
            .put("name", "N")
            .put("email", "e")
            .put("school", "S")
            .put("major", " M ");

    register(request.toString())
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.studentId").value("x"))
        .andExpect(jsonPath("$.name").value("N"))
        .andExpect(jsonPath("$.email").value("e"))
        .andExpect(jsonPath("$.school").value("S"))
        .andExpect(jsonPath("$.major").value(" M "));
  }

  // Partitions: RS-06.
  @Test
  void registerStudentDuplicateId() throws Exception {
    ObjectNode request = validRequest();
    JsonNode first =
        JSON.readTree(
            register(request.toString())
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
    long beforeDuplicate = studentRepository.count();

    register(request.put("name", "Another Name").toString())
        .andExpect(status().isConflict())
        .andExpect(content().string("Student ID already registered"));

    assertEquals(beforeDuplicate, studentRepository.count());
    Student original = studentRepository.findById(first.get("id").asLong()).orElseThrow();
    assertEquals("Test Student", original.getName());
    assertEquals(first.get("apiKey").asString(), original.getApiKey());
  }

  private void assertUnreadableBody(String body) throws Exception {
    long before = studentRepository.count();

    register(body)
        .andExpect(status().isBadRequest())
        .andExpect(
            result ->
                assertEquals(
                    HttpMessageNotReadableException.class,
                    result.getResolvedException().getClass()));

    assertEquals(before, studentRepository.count());
  }

  private void assertValidationFailure(ObjectNode request) throws Exception {
    long before = studentRepository.count();

    register(request.toString())
        .andExpect(status().isBadRequest())
        .andExpect(content().string("Invalid student information"));

    assertEquals(before, studentRepository.count());
  }

  private ResultActions register(String body) throws Exception {
    return mockMvc.perform(
        post("/api/students").contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private static ObjectNode validRequest() {
    return JSON.createObjectNode()
        .put("studentId", "test123")
        .put("name", "Test Student")
        .put("email", "test@example.com")
        .put("school", "Columbia")
        .put("major", "Computer Science")
        .put("year", 1);
  }
}
