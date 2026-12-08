package com.studymate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.studymate.domain.Student;
import com.studymate.repository.StudentRepository;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests for lookup and registration in {@link StudentService}. */
@ExtendWith(MockitoExtension.class)
public class StudentServiceTest {

  @Mock private StudentRepository studentRepository;

  @InjectMocks private StudentService studentService;

  private Student student;

  @BeforeEach
  void setUp() {
    student = new Student();
    student.setStudentId("hc3689");
    student.setName("Kevin");
    student.setEmail("kevin@example.com");
    student.setSchool("Columbia");
    student.setMajor("Computer Science");
    student.setYear(1);
  }

  // AI-assisted (OpenAI Codex), reviewed by Kevin Chuang: original registration tests.
  // AI-modified (OpenAI Codex), reviewed by Kevin Chuang: expanded partitions and interactions.
  // AI-modified (Claude app), reviewed by Ugorji Benjamin Barrah: year of study is 1 to 5.
  // Partitions: RS-06, RS-08, RS-13.
  @ParameterizedTest
  @ValueSource(ints = {1, 2, 5})
  void registerStudentSuccess(int year) {
    student.setYear(year);
    when(studentRepository.existsByStudentId("hc3689")).thenReturn(false);
    when(studentRepository.save(any(Student.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    Student result = studentService.registerStudent(student);

    assertEquals("hc3689", result.getStudentId());
    assertNotNull(result.getApiKey());
    assertEquals(year, result.getYear());
    assertEquals(4, UUID.fromString(result.getApiKey()).version());
    verify(studentRepository).existsByApiKey(result.getApiKey());
    verify(studentRepository).save(student);
  }

  // Partitions: RS-02, RS-04.
  @ParameterizedTest(name = "{0} with {1}")
  @MethodSource("invalidTextFields")
  void registerStudentWithInvalidTextField(String field, String value) {
    setTextField(student, field, value);

    assertInvalidStudent(student);
  }

  static Stream<Arguments> invalidTextFields() {
    return Stream.of("studentId", "name", "email", "school", "major")
        .flatMap(
            field ->
                Stream.of(null, "", " \t ", "a".repeat(256))
                    .map(value -> Arguments.of(field, value)));
  }

  private static void setTextField(Student candidate, String field, String value) {
    switch (field) {
      case "studentId" -> candidate.setStudentId(value);
      case "name" -> candidate.setName(value);
      case "email" -> candidate.setEmail(value);
      case "school" -> candidate.setSchool(value);
      case "major" -> candidate.setMajor(value);
      default -> throw new IllegalArgumentException(field);
    }
  }

  // AI-modified (Claude app), reviewed by Ugorji Benjamin Barrah: 6 and MAX_VALUE now invalid.
  // Partitions: RS-09.
  @ParameterizedTest
  @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 6, Integer.MAX_VALUE})
  void registerStudentWithNonPositiveYear(int year) {
    student.setYear(year);

    assertInvalidStudent(student);
  }

  // Partitions: RS-11.
  @Test
  void registerStudentWithNullStudent() {
    assertInvalidStudent(null);
  }

  private void assertInvalidStudent(Student candidate) {
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class, () -> studentService.registerStudent(candidate));

    assertEquals("Invalid student information", error.getMessage());
    verifyNoInteractions(studentRepository);
  }

  // Partitions: RS-06.
  @Test
  void registerStudentWithDuplicateId() {
    when(studentRepository.existsByStudentId("hc3689")).thenReturn(true);

    IllegalStateException error =
        assertThrows(IllegalStateException.class, () -> studentService.registerStudent(student));

    assertEquals("Student ID already registered", error.getMessage());
    verify(studentRepository, never()).existsByApiKey(any());

    verify(studentRepository, never()).save(any(Student.class));
  }

  // Partitions: RS-13.
  @Test
  void registerStudentRetriesWhenGeneratedKeyAlreadyExists() {
    when(studentRepository.existsByApiKey(any())).thenReturn(true, false);
    when(studentRepository.save(student)).thenReturn(student);

    Student result = studentService.registerStudent(student);

    ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
    verify(studentRepository, times(2)).existsByApiKey(keys.capture());
    assertNotEquals(keys.getAllValues().get(0), result.getApiKey());
    assertEquals(keys.getValue(), result.getApiKey());
    assertEquals(4, UUID.fromString(result.getApiKey()).version());
    verify(studentRepository).save(student);
  }

  // Partitions: RS-13.
  @Test
  void findStudentByIdReturnsStoredStudent() {
    when(studentRepository.findById(1L)).thenReturn(Optional.of(student));

    assertEquals(student, studentService.findStudentById(1L));
  }

  // Partitions: RS-13.
  @Test
  void findStudentByIdReturnsNullForUnknownId() {
    when(studentRepository.findById(1L)).thenReturn(Optional.empty());

    assertNull(studentService.findStudentById(1L));
  }
}
