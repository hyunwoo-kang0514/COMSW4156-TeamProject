package com.studymate.repository;

import com.studymate.domain.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** JPA repository for {@link Student} records and API-key lookups. */
public interface StudentRepository extends JpaRepository<Student, Long> {

  /**
   * Checks whether a registered student has this API key.
   *
   * @param apiKey the key to look up
   * @return whether the key exists
   */
  boolean existsByApiKey(String apiKey);

  /**
   * Checks whether the supplied student ID is already registered.
   *
   * @param studentId the client-supplied identifier
   * @return whether the identifier exists
   */
  boolean existsByStudentId(String studentId);

  /**
   * Checks whether the named constraint in the current schema enforces uniqueness on student ID.
   *
   * <p>AI-generated (OpenAI Codex), reviewed by Kevin Chuang.
   *
   * @param constraintName the constraint name reported by the database
   * @return whether the constraint applies only to the student ID column
   */
  @Query(
      value = """
          SELECT COUNT(*) = 1 AND COALESCE(MIN(k.column_name) = 'student_id', FALSE)
          FROM information_schema.table_constraints t
          JOIN information_schema.key_column_usage k
            USING (constraint_catalog, constraint_schema, constraint_name, table_catalog,
                   table_schema, table_name)
          WHERE t.table_schema = CURRENT_SCHEMA AND t.table_name = 'student'
            AND t.constraint_type = 'UNIQUE' AND t.constraint_name = :name
          """,
      nativeQuery = true)
  boolean isStudentIdUniqueConstraint(@Param("name") String constraintName);
}
