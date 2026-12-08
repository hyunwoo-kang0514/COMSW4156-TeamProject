package com.studymate.service;

import com.studymate.domain.Student;
import com.studymate.repository.StudentRepository;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** Looks up and registers students. */
@Service
public class StudentService {

  // AI-modified (OpenAI Codex), reviewed by Kevin Chuang: enforce the VARCHAR(255) limit.
  private static final int MAX_TEXT_LENGTH = 255;
  private static final String DUPLICATE_STUDENT_ID = "Student ID already registered";

  // AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah: year of study, 1 to 5.
  /** Lowest accepted year of study. */
  static final int MIN_YEAR = 1;

  /** Highest accepted year of study. */
  static final int MAX_YEAR = 5;

  private final StudentRepository studentRepository;

  @Autowired
  public StudentService(StudentRepository studentRepository) {
    this.studentRepository = studentRepository;
  }

  /**
   * Find student by student id.
   *
   * @param studentId id of the student
   * @return corresponding Student object, return null if DNE
   */
  public Student findStudentById(Long studentId) {
    return studentRepository.findById(studentId).orElse(null);
  }

  /**
   * Register a new student.
   *
   * <p>AI-assisted (OpenAI Codex), reviewed by Kevin Chuang, for the original registration flow.
   *
   * @param student student information
   * @return registered student
   */
  public Student registerStudent(Student student) {

    if (student == null
        || invalidText(student.getStudentId())
        || invalidText(student.getName())
        || invalidText(student.getEmail())
        || invalidText(student.getSchool())
        || invalidText(student.getMajor())
        || student.getYear() < MIN_YEAR
        || student.getYear() > MAX_YEAR) {
      throw new IllegalArgumentException("Invalid student information");
    }

    if (studentRepository.existsByStudentId(student.getStudentId())) {
      throw new IllegalStateException(DUPLICATE_STUDENT_ID);
    }

    String apiKey = UUID.randomUUID().toString();

    while (studentRepository.existsByApiKey(apiKey)) {
      apiKey = UUID.randomUUID().toString();
    }

    student.setApiKey(apiKey);
    // AI-modified (OpenAI Codex), reviewed by Kevin Chuang: map racing student ID conflicts.
    try {
      return studentRepository.save(student);
    } catch (DataIntegrityViolationException exception) {
      if (exception.getCause() instanceof ConstraintViolationException violation
          && "23505".equals(violation.getSQLState())
          && studentRepository.isStudentIdUniqueConstraint(violation.getConstraintName())) {
        throw new IllegalStateException(DUPLICATE_STUDENT_ID, exception);
      }
      throw exception;
    }
  }

  private static boolean invalidText(String value) {
    return value == null
        || value.isBlank()
        || value.codePointCount(0, value.length()) > MAX_TEXT_LENGTH;
  }
}
